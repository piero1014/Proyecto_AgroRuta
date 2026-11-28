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
import '../widgets/place_field.dart';

/// Publicar necesidad de compra (`POST /purchase-requests`, contracts §5.1).
/// El horario y "¿necesitas transporte?" no son campos del contrato: se envían dentro de `terms` (texto visible para
/// el vendedor) y no se presentan como datos estructurados.
class CreateNeedScreen extends StatefulWidget {
  const CreateNeedScreen({super.key});

  @override
  State<CreateNeedScreen> createState() => _CreateNeedScreenState();
}

class _CreateNeedScreenState extends State<CreateNeedScreen> {
  final _s = AppServices.instance;
  String? _product;
  final _other = TextEditingController();
  final _qty = TextEditingController();
  String _unit = 'KG';
  String? _quality;
  final _maxPrice = TextEditingController();
  DateTime _date = DateTime.now().add(const Duration(days: 2));
  TimeOfDay? _fromTime;
  TimeOfDay? _toTime;
  late final _location = PlaceController(
    text: _s.session.profile?.fields?.locationDescription ?? '',
    latitude: _s.session.profile?.fields?.latitude,
    longitude: _s.session.profile?.fields?.longitude,
  );
  bool? _needsTransport;
  final _notes = TextEditingController();
  Map<String, String> _errors = {};
  bool _busy = false;

  @override
  void initState() {
    super.initState();
  }

  @override
  void dispose() {
    for (final c in [_other, _qty, _maxPrice, _notes]) {
      c.dispose();
    }
    _location.dispose();
    super.dispose();
  }

  String? get _code => _product == 'OTHER' ? toProductCode(_other.text) : _product;
  double? _num(TextEditingController c) => double.tryParse(c.text.trim().replaceAll(',', '.'));
  String _hm(TimeOfDay t) => '${t.hour.toString().padLeft(2, '0')}:${t.minute.toString().padLeft(2, '0')}';

  Future<void> _submit() async {
    final e = <String, String>{};
    if (_code == null || _code!.isEmpty) e['productType'] = 'Elige un producto';
    final q = _num(_qty);
    if (q == null || q <= 0) e['requestedQuantity'] = 'Cantidad mayor que 0';
    final price = _maxPrice.text.trim().isEmpty ? null : _num(_maxPrice);
    if (_maxPrice.text.trim().isNotEmpty && (price == null || price <= 0)) e['targetPrice'] = 'Precio no válido';
    if (_location.description.text.trim().isEmpty) e['deliveryLocation'] = 'Indica dónde recibes el producto';
    if (_needsTransport == null) e['transport'] = 'Indica si necesitas transporte';
    setState(() => _errors = e);
    if (e.isNotEmpty) return;

    final terms = [
      if (_fromTime != null && _toTime != null) 'Horario de recepción: ${_hm(_fromTime!)} - ${_hm(_toTime!)}',
      _needsTransport! ? 'Transporte: se requiere (el comprador solicitará transporte).' : 'Transporte: el vendedor entrega.',
      if (_notes.text.trim().isNotEmpty) _notes.text.trim(),
    ].join('\n');

    setState(() => _busy = true);
    try {
      await _s.market.createPurchaseRequest({
        'buyerParticipantId': _s.session.participantId,
        'actingCapability': _s.session.firstCapability(['COLLECTOR', 'INTERMEDIARY', 'BUYER']),
        'productType': _code,
        'requestedQuantity': q,
        'unit': _unit,
        'qualityRequirements': _quality,
        'deliveryLocation': _location.toJson(),
        'requiredAt': toIsoDate(_date),
        'targetPrice': price,
        'currency': price == null ? null : 'PEN',
        'terms': terms,
      });
      if (!mounted) return;
      showSnack(context, 'Necesidad publicada: los productores ya pueden verla');
      Navigator.pop(context, true);
    } on ApiException catch (err) {
      if (err.details.isNotEmpty) setState(() => _errors = {for (final d in err.details) d.field ?? 'general': d.message});
      if (mounted) await showErrorDialog(context, err);
    } catch (err) {
      if (mounted) await showErrorDialog(context, err);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Widget _label(String t) => Padding(padding: const EdgeInsets.only(top: 18, bottom: 8), child: Text(t.toUpperCase(), style: AppTextStyles.sectionLabel));

  Widget _errorText(String k) =>
      _errors[k] == null ? const SizedBox.shrink() : Padding(padding: const EdgeInsets.only(top: 4), child: Text(_errors[k]!, style: const TextStyle(color: AppColors.danger, fontSize: 12)));

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Publicar necesidad')),
      body: ListView(padding: const EdgeInsets.fromLTRB(16, 0, 16, 24), children: [
        _label('Producto'),
        Wrap(spacing: 8, runSpacing: 8, children: [
          for (final p in productCatalog)
            ChoiceChip(key: Key('need_${p.code}'), label: Text('${p.emoji} ${p.label}'), selected: _product == p.code, onSelected: (_) => setState(() => _product = p.code)),
          ChoiceChip(label: const Text('➕ Otro'), selected: _product == 'OTHER', onSelected: (_) => setState(() => _product = 'OTHER')),
        ]),
        if (_product == 'OTHER') Padding(padding: const EdgeInsets.only(top: 10), child: TextField(controller: _other, decoration: const InputDecoration(labelText: 'Nombre del producto'))),
        _errorText('productType'),
        _label('Cantidad'),
        Row(children: [
          Expanded(
            child: TextField(
              key: const Key('needQuantity'),
              controller: _qty,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: 'Cantidad', errorText: _errors['requestedQuantity']),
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
              onChanged: (v) => setState(() => _unit = v ?? 'KG'),
            ),
          ),
        ]),
        _label('Calidad'),
        Wrap(spacing: 8, children: [
          for (final q in qualityOptions)
            ChoiceChip(label: Text(qualityLabel(q)), selected: _quality == q, onSelected: (_) => setState(() => _quality = _quality == q ? null : q)),
        ]),
        _label('Precio máximo'),
        TextField(
          key: const Key('needPrice'),
          controller: _maxPrice,
          keyboardType: const TextInputType.numberWithOptions(decimal: true),
          decoration: InputDecoration(labelText: 'Hasta (por ${unitLabel(_unit)}, opcional)', prefixText: 'S/ ', errorText: _errors['targetPrice']),
        ),
        _label('Fecha y horario'),
        ListTile(
          contentPadding: EdgeInsets.zero,
          leading: const Icon(Icons.event_outlined),
          title: Text('Para el ${formatShortDate(_date)}'),
          subtitle: _errors['requiredAt'] == null ? null : Text(_errors['requiredAt']!, style: const TextStyle(color: AppColors.danger)),
          trailing: const Icon(Icons.edit_calendar_outlined),
          onTap: () async {
            final d = await showDatePicker(context: context, initialDate: _date, firstDate: DateTime.now(), lastDate: DateTime.now().add(const Duration(days: 365)));
            if (d != null) setState(() => _date = d);
          },
        ),
        Row(children: [
          Expanded(
            child: OutlinedButton.icon(
              icon: const Icon(Icons.schedule),
              label: Text(_fromTime == null ? 'Desde' : _hm(_fromTime!)),
              onPressed: () async {
                final t = await showTimePicker(context: context, initialTime: _fromTime ?? const TimeOfDay(hour: 8, minute: 0));
                if (t != null) setState(() => _fromTime = t);
              },
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: OutlinedButton.icon(
              icon: const Icon(Icons.schedule),
              label: Text(_toTime == null ? 'Hasta' : _hm(_toTime!)),
              onPressed: () async {
                final t = await showTimePicker(context: context, initialTime: _toTime ?? const TimeOfDay(hour: 10, minute: 0));
                if (t != null) setState(() => _toTime = t);
              },
            ),
          ),
        ]),
        _label('Ubicación de entrega'),
        PlaceField(
          fieldKey: const Key('needLocation'),
          controller: _location,
          label: 'Lugar de entrega',
          hint: 'Chorrillos, Lima',
          errorText: _errors['deliveryLocation'] ?? _errors['deliveryLocation.description'],
        ),
        _label('¿Necesitas transporte?'),
        Row(children: [
          Expanded(child: ChoiceChip(key: const Key('needsTransportYes'), label: const Center(child: Text('Sí')), selected: _needsTransport == true, onSelected: (_) => setState(() => _needsTransport = true))),
          const SizedBox(width: 10),
          Expanded(child: ChoiceChip(key: const Key('needsTransportNo'), label: const Center(child: Text('No')), selected: _needsTransport == false, onSelected: (_) => setState(() => _needsTransport = false))),
        ]),
        _errorText('transport'),
        if (_needsTransport == true)
          const Padding(
            padding: EdgeInsets.only(top: 6),
            child: Text('Cuando cierres el acuerdo podrás publicar la solicitud de transporte con un toque.', style: AppTextStyles.muted),
          ),
        const SizedBox(height: 12),
        TextField(controller: _notes, maxLines: 2, decoration: const InputDecoration(labelText: 'Observaciones (opcional)')),
        const SizedBox(height: 20),
        PrimaryButton(key: const Key('publishNeed'), label: 'Publicar necesidad', icon: Icons.campaign_outlined, busy: _busy, onPressed: _submit),
      ]),
    );
  }
}
