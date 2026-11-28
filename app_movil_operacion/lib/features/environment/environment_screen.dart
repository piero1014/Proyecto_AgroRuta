import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../../core/api/api_exception.dart';
import '../../core/ui/error_presenter.dart';
import '../../core/util/formatters.dart';
import '../transport/screens/widgets.dart';
import '../transport/transport_models.dart';
import 'environment_models.dart';

/// Registro de observaciones ambientales, separado del GPS (contracts §6.3).
/// No existe la fuente "teléfono": la temperatura del celular no se registra.
class EnvironmentScreen extends StatefulWidget {
  const EnvironmentScreen({super.key, required this.op});

  final TransportOperation op;

  @override
  State<EnvironmentScreen> createState() => _EnvironmentScreenState();
}

class _EnvironmentScreenState extends State<EnvironmentScreen> {
  final _s = AppServices.instance;
  String _variable = EnvVariable.airTemperature;
  String _source = EnvSource.physicalSensor;
  String _scope = EnvScope.cargoCompartment;
  final _value = TextEditingController();
  final _sensor = TextEditingController();
  final _provider = TextEditingController();
  bool _attachLocation = false;
  Map<String, String> _errors = {};
  bool _busy = false;
  String? _resultText;

  /// Observación pendiente de confirmar. Se reutiliza (mismo clientObservationId) si el envío falla
  /// por red, para que el reintento sea idempotente.
  ObservationInput? _pending;
  Future<PageResult<EnvironmentalObservation>>? _list;

  @override
  void initState() {
    super.initState();
    _reloadList();
  }

  void _reloadList() => setState(() {
    _list = _s.environment.list(widget.op.id);
  });

  void _onSourceChanged(String s) {
    setState(() {
      _source = s;
      _pending = null;
      if (s == EnvSource.weatherEstimate) _scope = EnvScope.outdoorAmbient;
    });
  }

  Future<void> _submit() async {
    final value = double.tryParse(_value.text.replaceAll(',', '.'));
    if (value == null) {
      setState(() => _errors = {'value': 'Ingresa un número'});
      return;
    }
    double? lat;
    double? lon;
    if (_attachLocation && _s.tracking.lastFix != null) {
      lat = _s.tracking.lastFix!.latitude;
      lon = _s.tracking.lastFix!.longitude;
    }
    final input =
        _pending ??
        ObservationInput(
          variable: _variable,
          value: value,
          scope: _scope,
          sourceType: _source,
          sensorReference: _source == EnvSource.weatherEstimate ? null : _sensor.text,
          provider: _source == EnvSource.weatherEstimate ? _provider.text : null,
          capturedAt: DateTime.now().toUtc(),
          latitude: lat,
          longitude: lon,
        );
    final errs = input.validate();
    setState(() => _errors = errs);
    if (errs.isNotEmpty) return;
    setState(() {
      _busy = true;
      _resultText = null;
    });
    try {
      final r = await _s.environment.send(widget.op.id, [input]);
      _pending = null;
      if (r.rejected.isNotEmpty) {
        _resultText = 'Rechazada por el backend: ${r.rejected.join('; ')}';
      } else if (r.duplicates > 0) {
        _resultText = 'Ya estaba registrada (duplicado por clientObservationId).';
      } else {
        _resultText = 'Observación registrada.';
        _value.clear();
      }
      _reloadList();
    } on NetworkException catch (e) {
      _pending = input; // se conserva para reintentar con el mismo id
      if (mounted) await showErrorDialog(context, e);
    } catch (e) {
      _pending = null;
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final unit = EnvVariable.unitFor(_variable);
    return Scaffold(
      appBar: AppBar(title: const Text('Observaciones ambientales')),
      body: ListView(
        padding: const EdgeInsets.symmetric(vertical: 8),
        children: [
          Card(
            color: Colors.amber.shade50,
            margin: const EdgeInsets.all(12),
            child: const Padding(
              padding: EdgeInsets.all(12),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(Icons.info_outline),
                  SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      'Una estimación meteorológica o una medición ambiental NO equivale necesariamente a la temperatura '
                      'real del producto. Estos datos describen el ambiente exterior o el aire del compartimento de carga, '
                      'y no permiten afirmar que el producto sea inocuo o apto para consumo. '
                      'La temperatura del teléfono no se registra como observación.',
                    ),
                  ),
                ],
              ),
            ),
          ),
          SectionCard(
            title: 'Nueva observación',
            children: [
              DropdownButtonFormField<String>(
                isExpanded: true,
                initialValue: _variable,
                decoration: const InputDecoration(labelText: 'Variable', border: OutlineInputBorder()),
                items: [for (final v in EnvVariable.all) DropdownMenuItem(value: v, child: Text('${EnvVariable.label(v)} ($v)'))],
                onChanged: (v) => setState(() {
                  _variable = v!;
                  _pending = null;
                }),
              ),
              const SizedBox(height: 8),
              TextField(
                controller: _value,
                keyboardType: const TextInputType.numberWithOptions(decimal: true, signed: true),
                onChanged: (_) => _pending = null,
                decoration: InputDecoration(
                  labelText: 'Valor',
                  suffixText: '${EnvVariable.unitLabel(unit)} ($unit)',
                  helperText: 'Rango ${EnvVariable.min(_variable)} a ${EnvVariable.max(_variable)}, máx. 2 decimales',
                  errorText: _errors['value'],
                  border: const OutlineInputBorder(),
                ),
              ),
              const SizedBox(height: 8),
              DropdownButtonFormField<String>(
                isExpanded: true,
                initialValue: _source,
                decoration: const InputDecoration(labelText: 'Fuente', border: OutlineInputBorder()),
                items: [for (final s in EnvSource.all) DropdownMenuItem(value: s, child: Text(EnvSource.label(s)))],
                onChanged: (v) => _onSourceChanged(v!),
              ),
              const SizedBox(height: 8),
              DropdownButtonFormField<String>(
                isExpanded: true,
                key: ValueKey('scope-$_source'),
                initialValue: _scope,
                decoration: InputDecoration(labelText: 'Ámbito', border: const OutlineInputBorder(), errorText: _errors['scope']),
                items: [
                  for (final s in EnvScope.all)
                    if (_source != EnvSource.weatherEstimate || s == EnvScope.outdoorAmbient)
                      DropdownMenuItem(value: s, child: Text(EnvScope.label(s))),
                ],
                onChanged: (v) => setState(() {
                  _scope = v!;
                  _pending = null;
                }),
              ),
              const SizedBox(height: 8),
              if (_source != EnvSource.weatherEstimate)
                TextField(
                  controller: _sensor,
                  onChanged: (_) => _pending = null,
                  decoration: InputDecoration(
                    labelText: _source == EnvSource.physicalSensor
                        ? 'Referencia del sensor (obligatoria)'
                        : 'Referencia del instrumento (opcional)',
                    hintText: 'LOGGER-01',
                    errorText: _errors['sensorReference'],
                    border: const OutlineInputBorder(),
                  ),
                ),
              if (_source == EnvSource.weatherEstimate)
                TextField(
                  controller: _provider,
                  onChanged: (_) => _pending = null,
                  decoration: InputDecoration(
                    labelText: 'Proveedor de la estimación (obligatorio)',
                    errorText: _errors['provider'],
                    border: const OutlineInputBorder(),
                  ),
                ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: _attachLocation,
                onChanged: (v) => setState(() => _attachLocation = v ?? false),
                title: const Text('Adjuntar la última ubicación GPS del teléfono'),
                subtitle: Text(
                  _s.tracking.lastFix == null ? 'No hay lectura GPS reciente' : 'Ubicación de la observación, no del producto',
                ),
              ),
              if (_errors['latitude'] != null) Text(_errors['latitude']!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
              if (_pending != null)
                const Text('Hay una observación sin confirmar por falta de conexión; "Registrar" la reintenta con el mismo id.'),
              const SizedBox(height: 8),
              FilledButton.icon(onPressed: _busy ? null : _submit, icon: const Icon(Icons.send), label: const Text('Registrar')),
              if (_resultText != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(_resultText!)),
            ],
          ),
          FutureBuilder<PageResult<EnvironmentalObservation>>(
            future: _list,
            builder: (context, snap) {
              if (snap.connectionState != ConnectionState.done) {
                return const Padding(padding: EdgeInsets.all(16), child: LinearProgressIndicator());
              }
              if (snap.hasError) return ErrorPanel(error: snap.error!, onRetry: _reloadList);
              final items = snap.data!.content;
              return SectionCard(
                title: 'Registradas (${snap.data!.totalElements})',
                children: [
                  if (items.isEmpty) const Text('Sin observaciones.'),
                  for (final o in items)
                    ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: Icon(o.measured ? Icons.sensors : Icons.cloud),
                      title: Text(
                        '${EnvVariable.label(o.variable)}: ${o.value} ${EnvVariable.unitLabel(o.unit)} · ${EnvScope.label(o.scope)}',
                      ),
                      subtitle: Text(
                        '${EnvSource.label(o.sourceType)}${o.measured ? ' (medido)' : ' (estimado)'} · ${formatDateTime(o.capturedAt)}\n${o.interpretation}',
                      ),
                      isThreeLine: true,
                    ),
                ],
              );
            },
          ),
        ],
      ),
    );
  }
}
