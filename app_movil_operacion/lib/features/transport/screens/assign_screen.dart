import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/api/api_exception.dart';
import '../../../core/ui/error_presenter.dart';
import '../transport_models.dart';

/// C. Asignación: `{ participantId, vehicle: { plate, vehicleType, description? }, driverName? }`.
class AssignScreen extends StatefulWidget {
  const AssignScreen({super.key, required this.op});

  final TransportOperation op;

  @override
  State<AssignScreen> createState() => _AssignScreenState();
}

class _AssignScreenState extends State<AssignScreen> {
  final _s = AppServices.instance;
  final _formKey = GlobalKey<FormState>();
  late final _plate = TextEditingController(text: widget.op.vehicle?.plate);
  late final _type = TextEditingController(text: widget.op.vehicle?.vehicleType ?? 'REFRIGERATED_TRUCK');
  late final _desc = TextEditingController(text: widget.op.vehicle?.description);
  late final _driver = TextEditingController(text: widget.op.driverName);
  ApiException? _serverError;
  bool _busy = false;

  static final _plateRe = RegExp(r'^[A-Z0-9-]{5,10}$');
  static final _typeRe = RegExp(r'^[A-Z][A-Z0-9_]*$');

  Future<void> _submit() async {
    setState(() => _serverError = null);
    if (!_formKey.currentState!.validate()) return;
    setState(() => _busy = true);
    try {
      final op = await _s.transport.assign(
        widget.op.id,
        participantId: _s.session.participantId!,
        vehicle: Vehicle(plate: _plate.text.trim().toUpperCase(), vehicleType: _type.text.trim().toUpperCase(), description: _desc.text.trim()),
        driverName: _driver.text.trim(),
      );
      if (!mounted) return;
      showSnack(context, 'Vehículo ${op.vehicle?.plate} asignado. Estado: ${op.status}');
      Navigator.pop(context);
    } on ApiException catch (e) {
      setState(() => _serverError = e);
      _formKey.currentState!.validate();
      if (mounted) await showErrorDialog(context, e);
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Asignar vehículo y conductor')),
      body: Form(
        key: _formKey,
        child: ListView(padding: const EdgeInsets.all(16), children: [
          Text('Transportista (participantId): ${_s.session.participantId}', style: Theme.of(context).textTheme.bodySmall),
          const SizedBox(height: 12),
          TextFormField(
            controller: _plate,
            textCapitalization: TextCapitalization.characters,
            decoration: const InputDecoration(labelText: 'Placa *', hintText: 'ABC-123', border: OutlineInputBorder()),
            validator: (v) => _serverError?.messageFor('vehicle.plate') ??
                (_plateRe.hasMatch((v ?? '').trim().toUpperCase()) ? null : 'Mayúsculas, números o guion; 5 a 10 caracteres'),
          ),
          const SizedBox(height: 12),
          TextFormField(
            controller: _type,
            textCapitalization: TextCapitalization.characters,
            decoration: const InputDecoration(labelText: 'Tipo de vehículo (código) *', hintText: 'REFRIGERATED_TRUCK, TRUCK, VAN', border: OutlineInputBorder()),
            validator: (v) {
              final t = (v ?? '').trim().toUpperCase();
              if (_serverError?.messageFor('vehicle.vehicleType') != null) return _serverError!.messageFor('vehicle.vehicleType');
              return t.length <= 50 && _typeRe.hasMatch(t) ? null : 'Código en mayúsculas, p. ej. REFRIGERATED_TRUCK';
            },
          ),
          const SizedBox(height: 12),
          TextFormField(
            controller: _desc,
            maxLength: 200,
            decoration: const InputDecoration(labelText: 'Descripción del vehículo', border: OutlineInputBorder()),
          ),
          TextFormField(
            controller: _driver,
            maxLength: 150,
            decoration: const InputDecoration(labelText: 'Nombre del conductor', helperText: 'Dato operativo privado: no se publica', border: OutlineInputBorder()),
          ),
          const SizedBox(height: 12),
          FilledButton.icon(
            onPressed: _busy ? null : _submit,
            icon: const Icon(Icons.check),
            label: Text(widget.op.vehicle == null ? 'Asignar' : 'Reasignar'),
          ),
        ]),
      ),
    );
  }
}
