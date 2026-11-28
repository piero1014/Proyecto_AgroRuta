import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../../app_services.dart';
import '../../core/api/api_exception.dart';
import '../../core/ui/error_presenter.dart';
import '../../core/util/formatters.dart';
import 'lot_models.dart';

String _date(String? d) {
  if (d == null) return '—';
  final p = d.split('-');
  return p.length == 3 ? '${p[2]}/${p[1]}/${p[0]}' : d;
}

/// Lotes registrados (GET /lots) con acceso al registro de un lote nuevo.
class LotsScreen extends StatefulWidget {
  const LotsScreen({super.key});

  @override
  State<LotsScreen> createState() => _LotsScreenState();
}

class _LotsScreenState extends State<LotsScreen> {
  final _s = AppServices.instance;
  late Future<List<Lot>> _future;

  @override
  void initState() {
    super.initState();
    _future = _load();
  }

  Future<List<Lot>> _load() async => (await _s.lots.list(size: 50)).content;

  void _reload() => setState(() => _future = _load());

  Future<void> _register() async {
    final created = await Navigator.push<Lot>(context, MaterialPageRoute(builder: (_) => const LotRegisterScreen()));
    if (created != null && mounted) {
      await Navigator.push(context, MaterialPageRoute(builder: (_) => LotDetailScreen(lotId: created.id, initial: created, justCreated: true)));
      _reload();
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Lotes'), actions: [IconButton(tooltip: 'Recargar', onPressed: _reload, icon: const Icon(Icons.refresh))]),
      floatingActionButton: FloatingActionButton.extended(
        key: const Key('registerLot'),
        onPressed: _register,
        icon: const Icon(Icons.add),
        label: const Text('Registrar lote'),
      ),
      body: FutureBuilder<List<Lot>>(
        future: _future,
        builder: (context, snap) {
          if (snap.connectionState != ConnectionState.done) return const Center(child: CircularProgressIndicator());
          if (snap.hasError) return ListView(children: [ErrorPanel(error: snap.error!, onRetry: _reload)]);
          final lots = snap.data!;
          if (lots.isEmpty) return const Center(child: Text('Aún no hay lotes registrados.'));
          return RefreshIndicator(
            onRefresh: () async {
              _reload();
              await _future;
            },
            child: ListView.separated(
              padding: const EdgeInsets.only(bottom: 96),
              itemCount: lots.length,
              separatorBuilder: (_, _) => const Divider(height: 1),
              itemBuilder: (context, i) {
                final l = lots[i];
                return ListTile(
                  leading: Icon(l.isSubLot ? Icons.call_split : Icons.inventory_2),
                  title: Text('${l.code} · ${l.productType}${l.variety != null ? ' ${l.variety}' : ''}'),
                  subtitle: Text('${formatQuantity(l.quantity, l.unit)} · ${l.locationDescription}\n'
                      'Cosecha ${_date(l.harvestDate ?? l.productionDate)}${l.isSubLot ? ' · sublote' : ''}'),
                  isThreeLine: true,
                  onTap: () => Navigator.push(context, MaterialPageRoute(builder: (_) => LotDetailScreen(lotId: l.id))),
                );
              },
            ),
          );
        },
      ),
    );
  }
}

/// Formulario mínimo de registro de lote (POST /api/v1/lots). No simula persistencia: solo muestra
/// el resultado cuando el backend responde 201.
class LotRegisterScreen extends StatefulWidget {
  const LotRegisterScreen({super.key, this.today});

  /// Solo para pruebas (fecha de hoy fija).
  final DateTime? today;

  @override
  State<LotRegisterScreen> createState() => _LotRegisterScreenState();
}

class _LotRegisterScreenState extends State<LotRegisterScreen> {
  final _s = AppServices.instance;
  final _product = TextEditingController();
  final _variety = TextEditingController();
  final _quantity = TextEditingController();
  final _location = TextEditingController();
  final _lat = TextEditingController();
  final _lon = TextEditingController();
  final _producer = TextEditingController();
  String _unit = 'KG';
  DateTime? _harvest;
  DateTime? _production;
  Map<String, String> _errors = {};
  bool _sending = false;

  @override
  void initState() {
    super.initState();
    final p = _s.session.participant;
    if (p != null && p.capabilities.contains('PRODUCER')) _producer.text = p.displayName;
    // Al corregir un campo se quita su error (verificado en el teléfono: antes quedaba hasta reenviar).
    for (final (c, fields) in [
      (_product, ['productType']),
      (_variety, ['variety']),
      (_quantity, ['quantity']),
      (_location, ['productionLocation.description']),
      (_lat, ['productionLocation.latitude']),
      (_lon, ['productionLocation.latitude', 'productionLocation.longitude']),
      (_producer, ['producerName']),
    ]) {
      c.addListener(() {
        if (fields.any(_errors.containsKey)) setState(() => _errors = {..._errors}..removeWhere((k, _) => fields.contains(k)));
      });
    }
  }

  @override
  void dispose() {
    for (final c in [_product, _variety, _quantity, _location, _lat, _lon, _producer]) {
      c.dispose();
    }
    super.dispose();
  }

  double? _num(TextEditingController c) => double.tryParse(c.text.trim().replaceAll(',', '.'));

  CreateLotInput _input() => CreateLotInput(
        productType: _product.text.trim().toUpperCase(),
        variety: _variety.text.trim().isEmpty ? null : _variety.text.trim().toUpperCase(),
        quantity: _num(_quantity),
        unit: _unit,
        locationDescription: _location.text,
        latitude: _lat.text.trim().isEmpty ? null : _num(_lat),
        longitude: _lon.text.trim().isEmpty ? null : _num(_lon),
        producerName: _producer.text,
        productionDate: _production,
        harvestDate: _harvest,
      );

  Future<void> _pickDate(bool harvest) async {
    final now = widget.today ?? DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: (harvest ? _harvest : _production) ?? now,
      firstDate: DateTime(now.year - 5),
      lastDate: now,
    );
    if (picked != null) {
      setState(() {
        harvest ? _harvest = picked : _production = picked;
        _errors = {..._errors}..removeWhere((k, _) => k == 'harvestDate' || k == 'productionDate');
      });
    }
  }

  Future<void> _submit() async {
    final input = _input();
    final errors = input.validate(today: widget.today);
    if ((_lat.text.trim().isNotEmpty && input.latitude == null) || (_lon.text.trim().isNotEmpty && input.longitude == null)) {
      errors['productionLocation.latitude'] = 'Número no válido';
    }
    setState(() => _errors = errors);
    if (errors.isNotEmpty) return;
    setState(() => _sending = true);
    try {
      final lot = await _s.lots.create(input);
      if (mounted) Navigator.pop(context, lot);
    } on ApiException catch (e) {
      // Errores de validación del backend junto a cada campo, además del diálogo.
      setState(() => _errors = {for (final d in e.details) if (d.field != null) d.field!: d.message});
      if (mounted) await showErrorDialog(context, e);
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  InputDecoration _dec(String label, String field, {String? helper}) =>
      InputDecoration(labelText: label, helperText: helper, errorText: _errors[field], border: const OutlineInputBorder(), errorMaxLines: 2);

  @override
  Widget build(BuildContext context) {
    const gap = SizedBox(height: 12);
    return Scaffold(
      appBar: AppBar(title: const Text('Registrar lote')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          TextField(
            key: const Key('productType'),
            controller: _product,
            textCapitalization: TextCapitalization.characters,
            inputFormatters: [FilteringTextInputFormatter.allow(RegExp(r'[A-Za-z0-9_]'))],
            decoration: _dec('Producto (código) *', 'productType', helper: 'Ej.: AVOCADO, COFFEE, CACAO'),
          ),
          gap,
          TextField(
            key: const Key('variety'),
            controller: _variety,
            textCapitalization: TextCapitalization.characters,
            inputFormatters: [FilteringTextInputFormatter.allow(RegExp(r'[A-Za-z0-9_]'))],
            decoration: _dec('Variedad (código)', 'variety', helper: 'Ej.: HASS'),
          ),
          gap,
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                flex: 3,
                child: TextField(
                  key: const Key('quantity'),
                  controller: _quantity,
                  keyboardType: const TextInputType.numberWithOptions(decimal: true),
                  decoration: _dec('Cantidad *', 'quantity'),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                flex: 2,
                child: DropdownButtonFormField<String>(
                  initialValue: _unit,
                  decoration: _dec('Unidad *', 'unit'),
                  items: [for (final u in lotUnits) DropdownMenuItem(value: u, child: Text(unitLabel(u)))],
                  onChanged: (v) => setState(() => _unit = v ?? 'KG'),
                ),
              ),
            ],
          ),
          gap,
          TextField(key: const Key('location'), controller: _location, decoration: _dec('Lugar de producción *', 'productionLocation.description', helper: 'Ej.: Huaral, Lima, Peru')),
          gap,
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _lat,
                  keyboardType: const TextInputType.numberWithOptions(decimal: true, signed: true),
                  decoration: _dec('Latitud', 'productionLocation.latitude', helper: 'Opcional; no se publica'),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: TextField(
                  controller: _lon,
                  keyboardType: const TextInputType.numberWithOptions(decimal: true, signed: true),
                  decoration: _dec('Longitud', 'productionLocation.longitude'),
                ),
              ),
            ],
          ),
          gap,
          TextField(
            key: const Key('producerName'),
            controller: _producer,
            decoration: _dec('Nombre público del productor *', 'producerName', helper: 'Se muestra en la ficha pública del QR'),
          ),
          gap,
          OutlinedButton.icon(
            key: const Key('harvestDate'),
            onPressed: () => _pickDate(true),
            icon: const Icon(Icons.event),
            label: Text(_harvest == null ? 'Fecha de cosecha' : 'Cosecha: ${_date(formatCalendarDate(_harvest!))}'),
          ),
          OutlinedButton.icon(
            onPressed: () => _pickDate(false),
            icon: const Icon(Icons.event_note),
            label: Text(_production == null ? 'Fecha de producción (opcional)' : 'Producción: ${_date(formatCalendarDate(_production!))}'),
          ),
          for (final f in ['harvestDate', 'productionDate'])
            if (_errors[f] != null) Text(_errors[f]!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
          const SizedBox(height: 20),
          FilledButton.icon(
            key: const Key('submitLot'),
            onPressed: _sending ? null : _submit,
            icon: _sending ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2)) : const Icon(Icons.save),
            label: Text(_sending ? 'Registrando…' : 'Registrar lote'),
          ),
        ],
      ),
    );
  }
}

/// Resultado/detalle: código legible, QR de `publicTraceabilityUrl` y datos devueltos por el backend.
class LotDetailScreen extends StatefulWidget {
  const LotDetailScreen({super.key, required this.lotId, this.initial, this.justCreated = false});

  final String lotId;
  final Lot? initial;
  final bool justCreated;

  @override
  State<LotDetailScreen> createState() => _LotDetailScreenState();
}

class _LotDetailScreenState extends State<LotDetailScreen> {
  late Future<Lot> _future;

  @override
  void initState() {
    super.initState();
    _future = widget.initial != null ? Future.value(widget.initial) : AppServices.instance.lots.get(widget.lotId);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Lote')),
      body: FutureBuilder<Lot>(
        future: _future,
        builder: (context, snap) {
          if (snap.connectionState != ConnectionState.done) return const Center(child: CircularProgressIndicator());
          if (snap.hasError) {
            return ListView(children: [
              ErrorPanel(error: snap.error!, onRetry: () => setState(() => _future = AppServices.instance.lots.get(widget.lotId))),
            ]);
          }
          final l = snap.data!;
          final theme = Theme.of(context);
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (widget.justCreated)
                Card(
                  color: theme.colorScheme.primaryContainer,
                  child: const ListTile(leading: Icon(Icons.check_circle), title: Text('Lote registrado en el servidor')),
                ),
              Text(l.code, key: const Key('lotCode'), style: theme.textTheme.headlineMedium?.copyWith(fontWeight: FontWeight.bold)),
              Text('${l.productType}${l.variety != null ? ' · ${l.variety}' : ''} · ${formatQuantity(l.quantity, l.unit)}'),
              const SizedBox(height: 16),
              if (l.publicTraceabilityUrl != null) ...[
                Center(
                  child: Container(
                    color: Colors.white,
                    padding: const EdgeInsets.all(8),
                    child: QrImageView(data: l.publicTraceabilityUrl!, size: 220, semanticsLabel: 'QR del lote ${l.code}'),
                  ),
                ),
                const SizedBox(height: 8),
                SelectableText(l.publicTraceabilityUrl!, key: const Key('publicUrl'), textAlign: TextAlign.center, style: theme.textTheme.bodySmall),
                TextButton.icon(
                  onPressed: () async {
                    await Clipboard.setData(ClipboardData(text: l.publicTraceabilityUrl!));
                    if (context.mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('URL copiada')));
                  },
                  icon: const Icon(Icons.copy),
                  label: const Text('Copiar URL pública'),
                ),
              ] else
                const Text('El lote no tiene un QR público activo.'),
              const Divider(height: 32),
              _kv('Origen', l.locationDescription),
              _kv('Productor (público)', l.producerName),
              _kv('Cosecha', _date(l.harvestDate)),
              _kv('Producción', _date(l.productionDate)),
              _kv('Disponible', formatQuantity(l.availableQuantity, l.unit)),
              _kv('Tipo', l.isSubLot ? 'Sublote' : 'Lote original'),
              _kv('Registrado', formatDateTime(l.createdAt)),
              _kv('Estado', l.traceabilityStatus),
            ],
          );
        },
      ),
    );
  }

  Widget _kv(String k, String v) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          SizedBox(width: 140, child: Text(k, style: const TextStyle(color: Colors.black54))),
          Expanded(child: Text(v)),
        ]),
      );
}
