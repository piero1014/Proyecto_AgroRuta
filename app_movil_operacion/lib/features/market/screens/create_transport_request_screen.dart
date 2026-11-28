import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/api/api_exception.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/ui/components.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/catalog.dart';
import '../../../core/util/formatters.dart';
import '../market_models.dart';
import '../widgets/place_field.dart';

/// Solicitar transporte (`POST /transport-requests`, contracts §9). Si viene de un acuerdo comercial, se vincula
/// con `relatedCommercialAgreementId` y se precargan producto y cantidad (el backend exige ser parte del acuerdo).
class CreateTransportRequestScreen extends StatefulWidget {
  const CreateTransportRequestScreen({super.key, this.commercialAgreementId});

  final String? commercialAgreementId;

  @override
  State<CreateTransportRequestScreen> createState() => _CreateTransportRequestScreenState();
}

class _CreateTransportRequestScreenState extends State<CreateTransportRequestScreen> {
  final _s = AppServices.instance;
  final _cargo = TextEditingController();
  final _qty = TextEditingController();
  final _pickup = PlaceController();
  final _delivery = TextEditingController();
  final _price = TextEditingController();
  final _notes = TextEditingController();
  String _unit = 'KG';
  String? _productType;
  String? _actingCapability;
  DateTime _date = DateTime.now().add(const Duration(days: 1));
  bool _refrigerated = false;
  Map<String, String> _errors = {};
  bool _busy = false;
  bool _loading = false;
  CommercialAgreement? _agreement;

  @override
  void initState() {
    super.initState();
    if (widget.commercialAgreementId != null) _prefill();
  }

  Future<void> _prefill() async {
    setState(() => _loading = true);
    try {
      final a = await _s.market.getCommercialAgreement(widget.commercialAgreementId!);
      final me = _s.session.participantId;
      final p = productInfo(a.productType);
      setState(() {
        _agreement = a;
        _productType = a.productType;
        _unit = a.unit;
        _qty.text = formatQuantity(a.quantity);
        _cargo.text = '${p.label} ${formatQuantity(a.quantity, a.unit)}';
        _actingCapability = a.seller.participantId == me ? a.seller.capability : a.buyer.capability;
      });
    } catch (e) {
      if (mounted) showSnack(context, 'No se pudo cargar el acuerdo: ${PresentedError.of(e).title}');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  void dispose() {
    for (final c in [_cargo, _qty, _delivery, _price, _notes]) {
      c.dispose();
    }
    _pickup.dispose();
    super.dispose();
  }

  double? _num(TextEditingController c) => double.tryParse(c.text.trim().replaceAll(',', '.'));

  Future<void> _submit() async {
    final today = DateTime.now();
    final e = <String, String>{};
    if (_cargo.text.trim().isEmpty) e['cargoDescription'] = 'Describe la carga';
    final q = _num(_qty);
    if (q == null || q <= 0) e['quantity'] = 'Cantidad mayor que 0';
    if (_pickup.description.text.trim().isEmpty) e['pickupLocation'] = 'Indica dónde se recoge';
    if (_delivery.text.trim().isEmpty) e['deliveryLocation'] = 'Indica a dónde se lleva';
    if (_pickup.description.text.trim().isNotEmpty && _pickup.description.text.trim().toLowerCase() == _delivery.text.trim().toLowerCase()) {
      e['deliveryLocation'] = 'El destino debe ser distinto del recojo';
    }
    final price = _price.text.trim().isEmpty ? null : _num(_price);
    if (_price.text.trim().isNotEmpty && (price == null || price <= 0)) e['targetPrice'] = 'Precio mayor que 0';
    if (DateTime(_date.year, _date.month, _date.day).isBefore(DateTime(today.year, today.month, today.day))) {
      e['requiredDate'] = 'La fecha no puede ser pasada';
    }
    setState(() => _errors = e);
    if (e.isNotEmpty) return;

    final capability = _actingCapability ??
        _s.session.firstCapability(['PRODUCER', 'COLLECTOR', 'INTERMEDIARY', 'BUYER', 'SELLER', 'CARRIER']);
    setState(() => _busy = true);
    try {
      await _s.market.createTransportRequest({
        'requesterParticipantId': _s.session.participantId,
        'actingCapability': capability,
        'cargoDescription': _cargo.text.trim(),
        'productType': _productType,
        'quantity': q,
        'unit': _unit,
        'pickupLocation': _pickup.toJson(),
        'deliveryLocation': {'description': _delivery.text.trim()},
        'requiredDate': toIsoDate(_date),
        'refrigerationRequired': _refrigerated,
        'specialRequirements': _notes.text.trim().isEmpty ? null : _notes.text.trim(),
        'targetPrice': price,
        'pricingBasis': price == null ? null : 'FLAT',
        'currency': price == null ? null : 'PEN',
        'relatedCommercialAgreementId': widget.commercialAgreementId,
      });
      if (!mounted) return;
      showSnack(context, 'Solicitud publicada: los transportistas ya pueden ofertar');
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

  String? _err(String k) => _errors[k] ?? _errors['$k.description'];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Solicitar transporte')),
      body: _loading
          ? const LoadingState()
          : ListView(padding: const EdgeInsets.fromLTRB(16, 4, 16, 24), children: [
              if (_agreement != null)
                Container(
                  margin: const EdgeInsets.only(bottom: 12),
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(color: AppColors.limeSoft, borderRadius: BorderRadius.circular(14)),
                  child: Row(children: [
                    const Icon(Icons.link, color: AppColors.darkGreen),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        'Vinculada al acuerdo: ${productInfo(_agreement!.productType).label} ${formatQuantity(_agreement!.quantity, _agreement!.unit)}',
                        style: AppTextStyles.body,
                      ),
                    ),
                  ]),
                ),
              TextField(
                key: const Key('cargoDescription'),
                controller: _cargo,
                decoration: InputDecoration(labelText: '¿Qué se transporta?', hintText: 'Banano 80 kg en jabas', errorText: _err('cargoDescription')),
              ),
              const SizedBox(height: 12),
              Row(children: [
                Expanded(
                  child: TextField(
                    key: const Key('transportQuantity'),
                    controller: _qty,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: InputDecoration(labelText: 'Cantidad', errorText: _err('quantity')),
                  ),
                ),
                const SizedBox(width: 10),
                SizedBox(
                  width: 110,
                  child: DropdownButtonFormField<String>(
                    initialValue: _unit,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Unidad'),
                    items: [for (final u in ['KG', 'T', 'BOX', 'UNIT']) DropdownMenuItem(value: u, child: Text(unitLabel(u)))],
                    onChanged: _agreement != null ? null : (v) => setState(() => _unit = v ?? 'KG'),
                  ),
                ),
              ]),
              const SizedBox(height: 12),
              PlaceField(
                fieldKey: const Key('pickup'),
                controller: _pickup,
                label: 'Recojo',
                icon: Icons.radio_button_checked,
                errorText: _err('pickupLocation'),
              ),
              const SizedBox(height: 12),
              TextField(
                key: const Key('delivery'),
                controller: _delivery,
                decoration: InputDecoration(labelText: 'Entrega', prefixIcon: const Icon(Icons.place, color: AppColors.darkGreen), errorText: _err('deliveryLocation')),
              ),
              const SizedBox(height: 12),
              ListTile(
                contentPadding: EdgeInsets.zero,
                leading: const Icon(Icons.event_outlined),
                title: const Text('Fecha requerida'),
                subtitle: Text(_errors['requiredDate'] ?? formatShortDate(_date),
                    style: _errors['requiredDate'] != null ? const TextStyle(color: AppColors.danger) : null),
                trailing: const Icon(Icons.edit_calendar_outlined),
                onTap: () async {
                  final d = await showDatePicker(
                    context: context,
                    initialDate: _date,
                    firstDate: DateTime.now(),
                    lastDate: DateTime.now().add(const Duration(days: 365)),
                  );
                  if (d != null) setState(() => _date = d);
                },
              ),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Requiere refrigeración'),
                value: _refrigerated,
                onChanged: (v) => setState(() => _refrigerated = v),
              ),
              const SizedBox(height: 4),
              TextField(
                key: const Key('targetPrice'),
                controller: _price,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                decoration: InputDecoration(
                  labelText: 'Precio sugerido por el viaje (opcional)',
                  prefixText: 'S/ ',
                  helperText: 'Los transportistas pueden aceptarlo o proponer otro',
                  errorText: _err('targetPrice'),
                ),
              ),
              const SizedBox(height: 12),
              TextField(
                controller: _notes,
                maxLines: 2,
                decoration: const InputDecoration(labelText: 'Requisitos especiales (opcional)', hintText: 'No apilar más de 8 jabas…'),
              ),
              const SizedBox(height: 20),
              PrimaryButton(key: const Key('submitTransportRequest'), label: 'Publicar solicitud', icon: Icons.local_shipping_outlined, busy: _busy, onPressed: _submit),
            ]),
    );
  }
}
