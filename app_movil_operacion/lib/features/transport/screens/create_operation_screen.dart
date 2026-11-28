import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/config/app_config.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/formatters.dart';
import '../transport_models.dart';
import 'transport_detail_screen.dart';
import 'widgets.dart';

/// Crea la operación de transporte a partir de un acuerdo logístico activo (solo el transportista).
/// El intervalo de captura GPS se define aquí y el backend lo devuelve como `trackingIntervalMinutes`.
class CreateOperationScreen extends StatefulWidget {
  const CreateOperationScreen({super.key, required this.agreement});

  final LogisticsAgreement agreement;

  @override
  State<CreateOperationScreen> createState() => _CreateOperationScreenState();
}

class _CreateOperationScreenState extends State<CreateOperationScreen> {
  final _s = AppServices.instance;
  final _formKey = GlobalKey<FormState>();
  final _intervalCtrl = TextEditingController(text: '${AppConfig.defaultTrackingIntervalMinutes}');
  DateTime? _pickup;
  DateTime? _delivery;
  bool _busy = false;

  Future<DateTime?> _pickDateTime(DateTime? initial) async {
    final now = DateTime.now();
    final d = await showDatePicker(context: context, firstDate: now.subtract(const Duration(days: 1)), lastDate: now.add(const Duration(days: 365)), initialDate: initial ?? now);
    if (d == null || !mounted) return null;
    final t = await showTimePicker(context: context, initialTime: TimeOfDay.fromDateTime(initial ?? now));
    if (t == null) return null;
    return DateTime(d.year, d.month, d.day, t.hour, t.minute);
  }

  Future<void> _submit() async {
    if (!_formKey.currentState!.validate()) return;
    if (_pickup != null && _delivery != null && _delivery!.isBefore(_pickup!)) {
      showSnack(context, 'La entrega planificada no puede ser anterior al recojo');
      return;
    }
    setState(() => _busy = true);
    try {
      final op = await _s.transport.createOperation(
        widget.agreement.id,
        participantId: _s.session.participantId!,
        trackingIntervalMinutes: int.parse(_intervalCtrl.text),
        plannedPickupAt: _pickup,
        plannedDeliveryAt: _delivery,
      );
      if (!mounted) return;
      showSnack(context, 'Operación creada (${op.status}); ${op.lots.length} lote(s) precargado(s)');
      Navigator.pushReplacement(context, MaterialPageRoute(builder: (_) => TransportDetailScreen(operationId: op.id)));
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final a = widget.agreement;
    return Scaffold(
      appBar: AppBar(title: const Text('Crear operación de transporte')),
      body: Form(
        key: _formKey,
        child: ListView(
          padding: const EdgeInsets.symmetric(vertical: 8),
          children: [
            SectionCard(title: 'Acuerdo logístico', children: [
              InfoRow('Carga', a.cargoDescription),
              InfoRow('Cantidad', formatQuantity(a.quantity, a.unit)),
              InfoRow('Origen', a.pickupLocationDescription),
              InfoRow('Destino', a.deliveryLocationDescription),
              InfoRow('Fecha de servicio', a.serviceDate),
              InfoRow('Refrigeración', a.refrigerationRequired ? 'Requerida' : 'No'),
              InfoRow('Acuerdo comercial', a.relatedCommercialAgreementId == null ? 'No vinculado' : 'Vinculado (lotes se precargan)'),
            ]),
            Padding(
              padding: const EdgeInsets.all(12),
              child: TextFormField(
                controller: _intervalCtrl,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Intervalo de captura GPS (minutos)',
                  helperText: 'Entre 10 y 360. El móvil capturará con esta frecuencia durante el transporte.',
                  border: OutlineInputBorder(),
                ),
                validator: (v) {
                  final n = int.tryParse(v ?? '');
                  if (n == null || n < AppConfig.minTrackingIntervalMinutes || n > AppConfig.maxTrackingIntervalMinutes) {
                    return 'Debe ser un entero entre 10 y 360';
                  }
                  return null;
                },
              ),
            ),
            ListTile(
              title: const Text('Recojo planificado (opcional)'),
              subtitle: Text(formatDateTime(_pickup)),
              trailing: const Icon(Icons.event),
              onTap: () async {
                final v = await _pickDateTime(_pickup);
                if (v != null) setState(() => _pickup = v);
              },
            ),
            ListTile(
              title: const Text('Entrega planificada (opcional)'),
              subtitle: Text(formatDateTime(_delivery)),
              trailing: const Icon(Icons.event),
              onTap: () async {
                final v = await _pickDateTime(_delivery);
                if (v != null) setState(() => _delivery = v);
              },
            ),
            Padding(
              padding: const EdgeInsets.all(12),
              child: FilledButton.icon(
                onPressed: _busy ? null : _submit,
                icon: _busy ? const SizedBox.square(dimension: 16, child: CircularProgressIndicator(strokeWidth: 2)) : const Icon(Icons.add),
                label: const Text('Crear operación'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
