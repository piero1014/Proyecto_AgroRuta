import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/api/api_exception.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/ui/components.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/catalog.dart';
import '../../../core/util/formatters.dart';
import '../../lots/lot_models.dart';
import '../../tracking/location_source.dart';

/// Publicar producto (`POST /offers`, contracts §5.1) en pasos cortos:
/// Producto → Cantidad → Calidad → Precio → Disponibilidad → Ubicación → Confirmar.
/// Opcionalmente vincula un lote propio para que la oferta conserve la trazabilidad (QR).
class CreateOfferScreen extends StatefulWidget {
  const CreateOfferScreen({super.key});

  @override
  State<CreateOfferScreen> createState() => _CreateOfferScreenState();
}

class _CreateOfferScreenState extends State<CreateOfferScreen> {
  static const _titles = ['¿Qué vendes?', '¿Cuánto tienes?', 'Calidad', 'Precio', '¿Desde cuándo?', '¿Dónde se recoge?', 'Confirma y publica'];

  final _s = AppServices.instance;
  int _step = 0;

  String? _product;
  final _otherProduct = TextEditingController();
  final _variety = TextEditingController();
  final _qty = TextEditingController();
  String _unit = 'KG';
  String? _quality;
  String _priceMode = 'NEGOTIABLE';
  final _price = TextEditingController();
  DateTime _from = DateTime.now();
  final _location = TextEditingController();
  double? _lat;
  double? _lon;
  final _terms = TextEditingController();
  Lot? _lot;

  String? _error;
  bool _busy = false;
  bool _locating = false;

  @override
  void dispose() {
    for (final c in [_otherProduct, _variety, _qty, _price, _location, _terms]) {
      c.dispose();
    }
    super.dispose();
  }

  String? get _productCode => _product == 'OTHER' ? toProductCode(_otherProduct.text) : _product;
  double? get _quantity => double.tryParse(_qty.text.trim().replaceAll(',', '.'));
  double? get _unitPrice => double.tryParse(_price.text.trim().replaceAll(',', '.'));

  String? _validateStep(int step) => switch (step) {
        0 => (_productCode == null || _productCode!.isEmpty) ? 'Elige un producto' : null,
        1 => (_quantity == null || _quantity! <= 0)
            ? 'Indica una cantidad mayor que 0'
            : (_lot != null && _quantity! > (_lot!.availableQuantity ?? 0) + 1e-9)
                ? 'El lote vinculado solo tiene ${formatQuantity(_lot!.availableQuantity, _lot!.unit)} disponibles'
                : null,
        3 => _priceMode == 'QUOTE_REQUESTED'
            ? null
            : (_priceMode == 'FIXED' && (_unitPrice == null || _unitPrice! <= 0))
                ? 'Un precio fijo necesita el valor'
                : (_price.text.trim().isNotEmpty && (_unitPrice == null || _unitPrice! <= 0))
                    ? 'Precio no válido'
                    : null,
        5 => _location.text.trim().isEmpty ? 'Indica el lugar de recojo' : null,
        _ => null,
      };

  void _next() {
    final err = _validateStep(_step);
    setState(() => _error = err);
    if (err == null && _step < _titles.length - 1) setState(() => _step++);
  }

  void _back() {
    if (_step == 0) {
      Navigator.pop(context);
    } else {
      setState(() {
        _error = null;
        _step--;
      });
    }
  }

  Future<void> _useMyLocation() async {
    setState(() => _locating = true);
    try {
      final src = _s.tracking.location;
      await src.ensurePermission();
      final fix = await src.current();
      setState(() {
        _lat = double.parse(fix.latitude.toStringAsFixed(6));
        _lon = double.parse(fix.longitude.toStringAsFixed(6));
      });
    } on LocationPermissionException catch (e) {
      if (mounted) showSnack(context, e.message);
    } catch (e) {
      if (mounted) showSnack(context, 'No se pudo obtener la ubicación');
    } finally {
      if (mounted) setState(() => _locating = false);
    }
  }

  Future<void> _pickLot() async {
    final me = _s.session.participantId;
    final code = _productCode;
    final lot = await showModalBottomSheet<Lot>(
      context: context,
      showDragHandle: true,
      backgroundColor: AppColors.white,
      builder: (_) => FutureBuilder<List<Lot>>(
        future: () async {
          final page = await _s.lots.list(size: 100);
          final candidates = page.content.where((l) => l.productType == code && l.unit == _unit && (l.availableQuantity ?? 0) > 0);
          final mine = <Lot>[];
          for (final l in candidates.take(20)) {
            final full = await _s.lots.get(l.id); // el detalle indica quién registró el lote
            if (full.registeredByParticipantId == me) mine.add(full);
          }
          return mine;
        }(),
        builder: (ctx, snap) {
          if (snap.hasError) return ErrorState(error: snap.error!);
          if (!snap.hasData) return const SizedBox(height: 200, child: LoadingState());
          final lots = snap.data!;
          if (lots.isEmpty) {
            return const EmptyState(
              icon: Icons.qr_code_2,
              title: 'No tienes lotes disponibles de este producto',
              message: 'Registra un lote (con su QR) desde Perfil → Mis lotes para vender con trazabilidad.',
            );
          }
          return ListView(shrinkWrap: true, children: [
            for (final l in lots)
              ListTile(
                leading: const Icon(Icons.qr_code_2, color: AppColors.darkGreen),
                title: Text(l.code),
                subtitle: Text('${formatQuantity(l.availableQuantity, l.unit)} disponibles · ${l.locationDescription}'),
                onTap: () => Navigator.pop(ctx, l),
              ),
          ]);
        },
      ),
    );
    if (lot != null) setState(() => _lot = lot);
  }

  Future<void> _publish() async {
    final q = _quantity!;
    final price = _priceMode == 'QUOTE_REQUESTED' ? null : _unitPrice;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await _s.market.createOffer({
        'sellerParticipantId': _s.session.participantId,
        'actingCapability': _s.session.firstCapability(['PRODUCER', 'SELLER', 'COLLECTOR', 'INTERMEDIARY']),
        'productType': _productCode,
        'variety': _variety.text.trim().isEmpty ? null : toProductCode(_variety.text),
        'quantity': q,
        'unit': _unit,
        'qualityGrade': _quality,
        'items': _lot == null ? null : [
          {'lotId': _lot!.id, 'quantity': q, 'unit': _unit},
        ],
        'priceMode': _priceMode,
        'unitPrice': price,
        'currency': price == null ? null : 'PEN',
        'pickupLocation': {'description': _location.text.trim(), 'latitude': _lat, 'longitude': _lon},
        'availableFrom': toIsoDate(_from),
        'deliveryTerms': _terms.text.trim().isEmpty ? null : _terms.text.trim(),
      });
      if (!mounted) return;
      showSnack(context, '¡Producto publicado en el mercado!');
      Navigator.pop(context, true);
    } on ApiException catch (e) {
      setState(() => _error = e.details.isEmpty ? e.message : e.details.map((d) => d.toString()).join('\n'));
      if (mounted) await showErrorDialog(context, e);
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final last = _step == _titles.length - 1;
    return PopScope(
      canPop: _step == 0,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _back();
      },
      child: Scaffold(
        appBar: AppBar(
          title: const Text('Nuevo producto'),
          bottom: PreferredSize(
            preferredSize: const Size.fromHeight(6),
            child: LinearProgressIndicator(value: (_step + 1) / _titles.length, minHeight: 4, backgroundColor: AppColors.border),
          ),
        ),
        body: ListView(padding: const EdgeInsets.fromLTRB(16, 16, 16, 24), children: [
          Text('Paso ${_step + 1} de ${_titles.length}', style: AppTextStyles.muted),
          const SizedBox(height: 4),
          Text(_titles[_step], style: AppTextStyles.headline),
          const SizedBox(height: 16),
          _stepBody(),
          if (_error != null) ...[
            const SizedBox(height: 12),
            Text(_error!, key: const Key('offerError'), style: const TextStyle(color: AppColors.danger)),
          ],
        ]),
        bottomNavigationBar: SafeArea(
          child: Padding(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
            child: Row(children: [
              if (_step > 0) ...[
                Expanded(child: SecondaryButton(label: 'Atrás', onPressed: _busy ? null : _back)),
                const SizedBox(width: 10),
              ],
              Expanded(
                flex: 2,
                child: last
                    ? PrimaryButton(key: const Key('publishOffer'), label: 'Publicar', icon: Icons.storefront, busy: _busy, onPressed: _publish)
                    : PrimaryButton(key: const Key('nextStep'), label: 'Continuar', onPressed: _next),
              ),
            ]),
          ),
        ),
      ),
    );
  }

  Widget _stepBody() => switch (_step) {
        0 => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Wrap(spacing: 8, runSpacing: 8, children: [
              for (final p in productCatalog)
                ChoiceChip(
                  key: Key('product_${p.code}'),
                  label: Text('${p.emoji} ${p.label}'),
                  selected: _product == p.code,
                  onSelected: (_) => setState(() {
                    _product = p.code;
                    _lot = null;
                  }),
                ),
              ChoiceChip(label: const Text('➕ Otro'), selected: _product == 'OTHER', onSelected: (_) => setState(() => _product = 'OTHER')),
            ]),
            if (_product == 'OTHER') ...[
              const SizedBox(height: 12),
              TextField(controller: _otherProduct, decoration: const InputDecoration(labelText: 'Nombre del producto'), onChanged: (_) => setState(() {})),
            ],
            const SizedBox(height: 12),
            TextField(controller: _variety, decoration: const InputDecoration(labelText: 'Variedad (opcional)', hintText: 'Hass, Cavendish…')),
          ]),
        1 => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            Row(children: [
              Expanded(
                child: TextField(
                  key: const Key('offerQuantity'),
                  controller: _qty,
                  autofocus: true,
                  keyboardType: const TextInputType.numberWithOptions(decimal: true),
                  style: const TextStyle(fontSize: 22, fontWeight: FontWeight.w800),
                  decoration: const InputDecoration(labelText: 'Cantidad'),
                ),
              ),
              const SizedBox(width: 10),
              SizedBox(
                width: 120,
                child: DropdownButtonFormField<String>(
                  initialValue: _unit,
                  isExpanded: true,
                  decoration: const InputDecoration(labelText: 'Unidad'),
                  items: [for (final u in lotUnits) DropdownMenuItem(value: u, child: Text(unitLabel(u)))],
                  onChanged: (v) => setState(() {
                    _unit = v ?? 'KG';
                    _lot = null;
                  }),
                ),
              ),
            ]),
            const SizedBox(height: 16),
            AppCard(
              margin: EdgeInsets.zero,
              onTap: _pickLot,
              child: Row(children: [
                const Icon(Icons.qr_code_2, color: AppColors.darkGreen),
                const SizedBox(width: 10),
                Expanded(
                  child: Text(
                    _lot == null ? 'Vincular un lote con QR (opcional)' : 'Lote ${_lot!.code} · ${formatQuantity(_lot!.availableQuantity, _lot!.unit)} disponibles',
                    style: AppTextStyles.body,
                  ),
                ),
                if (_lot != null)
                  IconButton(icon: const Icon(Icons.close), onPressed: () => setState(() => _lot = null))
                else
                  const Icon(Icons.chevron_right),
              ]),
            ),
            const SizedBox(height: 6),
            const Text('Con un lote vinculado, el comprador podrá consultar el origen del producto.', style: AppTextStyles.muted),
          ]),
        2 => Wrap(spacing: 8, runSpacing: 8, children: [
            for (final q in qualityOptions)
              ChoiceChip(label: Text(qualityLabel(q)), selected: _quality == q, onSelected: (_) => setState(() => _quality = _quality == q ? null : q)),
          ]),
        3 => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            SegmentedButton<String>(
              segments: const [
                ButtonSegment(value: 'NEGOTIABLE', label: Text('Negociable')),
                ButtonSegment(value: 'FIXED', label: Text('Fijo')),
                ButtonSegment(value: 'QUOTE_REQUESTED', label: Text('A cotizar')),
              ],
              selected: {_priceMode},
              onSelectionChanged: (s) => setState(() => _priceMode = s.first),
            ),
            const SizedBox(height: 16),
            if (_priceMode != 'QUOTE_REQUESTED')
              TextField(
                key: const Key('offerPrice'),
                controller: _price,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                style: const TextStyle(fontSize: 22, fontWeight: FontWeight.w800),
                decoration: InputDecoration(
                  labelText: 'Precio por ${unitLabel(_unit)}${_priceMode == 'NEGOTIABLE' ? ' (referencial)' : ''}',
                  prefixText: 'S/ ',
                ),
              )
            else
              const Text('Los compradores te enviarán su propuesta de precio.', style: AppTextStyles.muted),
          ]),
        4 => ListTile(
            contentPadding: EdgeInsets.zero,
            leading: const Icon(Icons.event_available, color: AppColors.darkGreen),
            title: Text(formatShortDate(_from), style: AppTextStyles.cardTitle),
            subtitle: const Text('Fecha desde la que el producto está disponible'),
            trailing: const Icon(Icons.edit_calendar_outlined),
            onTap: () async {
              final d = await showDatePicker(
                context: context,
                initialDate: _from,
                firstDate: DateTime.now().subtract(const Duration(days: 1)),
                lastDate: DateTime.now().add(const Duration(days: 365)),
              );
              if (d != null) setState(() => _from = d);
            },
          ),
        5 => Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
            TextField(
              key: const Key('offerLocation'),
              controller: _location,
              decoration: InputDecoration(
                labelText: 'Lugar de recojo',
                hintText: 'Lurín, Lima',
                prefixIcon: const Icon(Icons.place_outlined),
                suffixIcon: _locating
                    ? const Padding(padding: EdgeInsets.all(12), child: SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2)))
                    : IconButton(tooltip: 'Usar mi ubicación', icon: const Icon(Icons.my_location), onPressed: _useMyLocation),
              ),
            ),
            const SizedBox(height: 6),
            Text(_lat == null ? 'Agrega tus coordenadas para aparecer en el mapa (próximo incremento).' : 'Coordenadas: $_lat, $_lon',
                style: AppTextStyles.muted),
          ]),
        _ => _summary(),
      };

  Widget _summary() {
    final p = productInfo(_productCode);
    final price = _priceMode == 'QUOTE_REQUESTED' ? null : _unitPrice;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      AppCard(
        margin: EdgeInsets.zero,
        highlighted: true,
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            Text(p.emoji, style: const TextStyle(fontSize: 34)),
            const SizedBox(width: 10),
            Expanded(child: Text([p.label, if (_variety.text.trim().isNotEmpty) _variety.text.trim()].join(' · '), style: AppTextStyles.headline)),
          ]),
          const SizedBox(height: 8),
          Text('${formatQuantity(_quantity, _unit)} disponibles', style: AppTextStyles.body),
          Text(
            _priceMode == 'QUOTE_REQUESTED' ? 'Precio a cotizar' : '${formatUnitPrice(price, 'PEN', _unit)} · ${_priceMode == 'FIXED' ? 'fijo' : 'negociable'}',
            style: AppTextStyles.price,
          ),
          const SizedBox(height: 8),
          Wrap(spacing: 14, runSpacing: 4, children: [
            InfoPill(Icons.place_outlined, _location.text.trim()),
            InfoPill(Icons.event_outlined, 'Desde ${formatShortDate(_from)}'),
            InfoPill(Icons.workspace_premium_outlined, qualityLabel(_quality)),
            if (_lot != null) InfoPill(Icons.qr_code_2, 'Lote ${_lot!.code}'),
          ]),
        ]),
      ),
      const SizedBox(height: 16),
      TextField(
        controller: _terms,
        maxLines: 3,
        maxLength: 1000,
        decoration: const InputDecoration(labelText: 'Observaciones (opcional)', hintText: 'Recojo en campo, empaque en jabas…'),
      ),
      const Text('Fotografías: aún no disponibles (el servidor no almacena imágenes en esta versión).', style: AppTextStyles.muted),
    ]);
  }
}
