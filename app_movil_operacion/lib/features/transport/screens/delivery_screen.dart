import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/api/api_exception.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/formatters.dart';
import '../../participants/participant.dart';
import '../transport_models.dart';
import 'widgets.dart';

class _DeliveryLine {
  _DeliveryLine(this.lot) : ctrl = TextEditingController(text: formatQuantity(lot.quantity));

  final CargoLot lot;
  final TextEditingController ctrl;

  double? get delivered => double.tryParse(ctrl.text.replaceAll(',', '.'));

  String? get error {
    final d = delivered;
    if (d == null) return 'Número inválido';
    if (d < 0) return 'No puede ser negativo';
    if (d > lot.quantity + 1e-9) return 'Supera lo transportado (${formatQuantity(lot.quantity, lot.unit)})';
    return null;
  }
}

/// G. Confirmación de entrega (contracts §6.4). La confirma el receptor: el contratante o el
/// comprador del acuerdo comercial vinculado.
const notReceiverMessage =
    'La entrega la confirma el receptor (quien contrató el transporte o el comprador del acuerdo comercial) desde su propia cuenta.';

class DeliveryScreen extends StatefulWidget {
  const DeliveryScreen({super.key, required this.op});

  final TransportOperation op;

  @override
  State<DeliveryScreen> createState() => _DeliveryScreenState();
}

class _DeliveryScreenState extends State<DeliveryScreen> {
  final _s = AppServices.instance;
  late final List<_DeliveryLine> _lines = widget.op.lots.map(_DeliveryLine.new).toList();
  final _obs = TextEditingController();
  final Map<String, Participant> _receivers = {};
  String? _receiverId;
  bool _notReceiver = false;
  String? _capability;
  String _status = ReceptionStatus.accepted;
  bool _statusTouched = false;
  bool _loading = true;
  bool _busy = false;
  Object? _loadError;
  ApiException? _serverError;
  Delivery? _result;

  @override
  void initState() {
    super.initState();
    _loadReceivers();
  }

  Future<void> _loadReceivers() async {
    setState(() {
      _loading = true;
      _loadError = null;
    });
    try {
      // Sprint 5 (ADR-042): la entrega la confirma el receptor con SU cuenta; el backend rechaza actuar por otro.
      final me = _s.session.participantId!;
      var eligible = me == widget.op.shipperParticipantId;
      if (!eligible && widget.op.relatedCommercialAgreementId != null) {
        try {
          eligible = (await _s.transport.getCommercialAgreementBuyer(widget.op.relatedCommercialAgreementId!)).participantId == me;
        } on ApiException catch (e) {
          if (e.kind != ErrorKind.forbidden) rethrow; // no es parte del acuerdo comercial
        }
      }
      if (eligible) {
        _receivers[me] = await _s.participants.get(me);
        _selectReceiver(me);
      } else {
        _notReceiver = true;
      }
    } catch (e) {
      _loadError = e;
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  void _selectReceiver(String id) {
    _receiverId = id;
    final caps = _receivers[id]?.capabilities ?? const [];
    _capability = caps.contains('BUYER') ? 'BUYER' : (caps.isEmpty ? null : caps.first);
  }

  double get _transported => _lines.fold(0.0, (s, l) => s + l.lot.quantity);
  double get _delivered => _lines.fold(0.0, (s, l) => s + (l.delivered ?? 0));

  void _recalc() {
    if (!_statusTouched) {
      _status = ReceptionStatus.suggest(_transported, _delivered, hasObservations: _obs.text.trim().isNotEmpty);
    }
    setState(() {});
  }

  String? _validate() {
    if (_notReceiver) return notReceiverMessage;
    if (_receiverId == null || _capability == null) return 'Selecciona el receptor y su capacidad';
    for (final l in _lines) {
      if (l.error != null) return '${l.lot.lotCode}: ${l.error}';
    }
    if (_status != ReceptionStatus.accepted && _obs.text.trim().isEmpty) return 'Las observaciones son obligatorias con $_status';
    return null;
  }

  Future<void> _submit() async {
    final err = _validate();
    if (err != null) {
      showSnack(context, err);
      return;
    }
    setState(() {
      _busy = true;
      _serverError = null;
    });
    try {
      final d = await _s.transport.confirmDelivery(
        widget.op.id,
        receiverParticipantId: _receiverId!,
        actingCapability: _capability!,
        receptionStatus: _status,
        lots: _lines.map((l) => DeliveredLotInput(l.lot.lotId, l.delivered!)).toList(),
        observations: _obs.text,
      );
      setState(() => _result = d);
    } on ApiException catch (e) {
      setState(() => _serverError = e);
      if (mounted) await showErrorDialog(context, e);
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_result != null) return _resultView(_result!);
    final unit = widget.op.unit;
    final diff = _transported - _delivered;
    return Scaffold(
      appBar: AppBar(title: const Text('Confirmar entrega')),
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : _loadError != null
          ? ListView(
              children: [ErrorPanel(error: _loadError!, onRetry: _loadReceivers)],
            )
          : _notReceiver
          ? ListView(
              padding: const EdgeInsets.all(24),
              children: [
                const Icon(Icons.person_search, size: 56),
                const SizedBox(height: 12),
                Text(notReceiverMessage, key: const Key('notReceiver'), textAlign: TextAlign.center),
              ],
            )
          : ListView(
              padding: const EdgeInsets.symmetric(vertical: 8),
              children: [
                SectionCard(
                  title: 'Receptor',
                  children: [
                    DropdownButtonFormField<String>(
                      isExpanded: true,
                      initialValue: _receiverId,
                      decoration: const InputDecoration(labelText: 'Quién recibe', border: OutlineInputBorder()),
                      items: [
                        for (final p in _receivers.values)
                          DropdownMenuItem(
                            value: p.id,
                            child: Text(
                              '${p.displayName} (${p.id == widget.op.shipperParticipantId ? 'contratante' : 'comprador'})',
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                      ],
                      onChanged: (v) => setState(() => _selectReceiver(v!)),
                    ),
                    const SizedBox(height: 8),
                    DropdownButtonFormField<String>(
                      isExpanded: true,
                      key: ValueKey(_receiverId),
                      initialValue: _capability,
                      decoration: const InputDecoration(labelText: 'Capacidad con la que actúa', border: OutlineInputBorder()),
                      items: [
                        for (final c in _receivers[_receiverId]?.capabilities ?? const <String>[])
                          DropdownMenuItem(value: c, child: Text('${capabilityLabel(c)} ($c)')),
                      ],
                      onChanged: (v) => setState(() => _capability = v),
                    ),
                  ],
                ),
                SectionCard(
                  title: 'Cantidades por lote',
                  children: [
                    for (final l in _lines)
                      Padding(
                        padding: const EdgeInsets.symmetric(vertical: 6),
                        child: Row(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(l.lot.lotCode, style: const TextStyle(fontWeight: FontWeight.w600)),
                                  Text('Transportado: ${formatQuantity(l.lot.quantity, l.lot.unit)}'),
                                  Text(
                                    'Diferencia: ${l.delivered == null ? '—' : formatQuantity(l.lot.quantity - l.delivered!, l.lot.unit)}',
                                  ),
                                ],
                              ),
                            ),
                            SizedBox(
                              width: 140,
                              child: TextField(
                                controller: l.ctrl,
                                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                                decoration: InputDecoration(
                                  labelText: 'Entregado',
                                  suffixText: unitLabel(l.lot.unit),
                                  errorText: l.error,
                                  errorMaxLines: 3,
                                  isDense: true,
                                ),
                                onChanged: (_) => _recalc(),
                              ),
                            ),
                          ],
                        ),
                      ),
                    const Divider(),
                    InfoRow('Total transportado', formatQuantity(_transported, unit)),
                    InfoRow('Total entregado', formatQuantity(_delivered, unit)),
                    InfoRow('Diferencia', formatQuantity(diff, unit)),
                  ],
                ),
                SectionCard(
                  title: 'Estado de recepción',
                  children: [
                    DropdownButtonFormField<String>(
                      isExpanded: true,
                      key: ValueKey('status-$_status'),
                      initialValue: _status,
                      decoration: InputDecoration(
                        border: const OutlineInputBorder(),
                        errorText: _serverError?.messageFor('receptionStatus'),
                        errorMaxLines: 3,
                        helperText: _statusTouched ? 'Elegido manualmente' : 'Sugerido según las cantidades',
                      ),
                      items: [
                        for (final s in ReceptionStatus.all) DropdownMenuItem(value: s, child: Text('${ReceptionStatus.label(s)} ($s)')),
                      ],
                      onChanged: (v) => setState(() {
                        _status = v!;
                        _statusTouched = true;
                      }),
                    ),
                    const SizedBox(height: 8),
                    TextField(
                      controller: _obs,
                      maxLines: 3,
                      maxLength: 1000,
                      onChanged: (_) => _recalc(),
                      decoration: InputDecoration(
                        labelText: _status == ReceptionStatus.accepted ? 'Observaciones (opcional)' : 'Observaciones (obligatorias)',
                        border: const OutlineInputBorder(),
                        errorText: _serverError?.messageFor('observations'),
                      ),
                    ),
                  ],
                ),
                if (_serverError != null && _serverError!.details.isNotEmpty)
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 12),
                    child: ErrorPanel(error: _serverError!),
                  ),
                Padding(
                  padding: const EdgeInsets.all(12),
                  child: FilledButton.icon(
                    onPressed: _busy ? null : _submit,
                    icon: const Icon(Icons.fact_check),
                    label: const Text('Confirmar entrega'),
                  ),
                ),
              ],
            ),
    );
  }

  Widget _resultView(Delivery d) {
    final transported = d.lots.fold(0.0, (s, l) => s + l.transportedQuantity);
    final delivered = d.lots.fold(0.0, (s, l) => s + l.deliveredQuantity);
    final unit = d.lots.isEmpty ? null : d.lots.first.unit;
    return Scaffold(
      appBar: AppBar(title: const Text('Entrega registrada')),
      body: ListView(
        padding: const EdgeInsets.symmetric(vertical: 8),
        children: [
          SectionCard(
            title: 'Resultado',
            children: [
              InfoRow('Estado de recepción', '${ReceptionStatus.label(d.receptionStatus)} (${d.receptionStatus})'),
              InfoRow(
                'Receptor',
                '${_receivers[d.receiver.participantId]?.displayName ?? d.receiver.participantId} (${d.receiver.capability})',
              ),
              InfoRow('Entregada', formatDateTime(d.deliveredAt)),
              InfoRow('Transportado', formatQuantity(transported, unit)),
              InfoRow('Entregado', formatQuantity(delivered, unit)),
              InfoRow('Diferencia', formatQuantity(transported - delivered, unit)),
              InfoRow('Observaciones', d.observations),
              for (final l in d.lots)
                Text(
                  '• ${l.lotCode}: entregado ${formatQuantity(l.deliveredQuantity, l.unit)} de ${formatQuantity(l.transportedQuantity, l.unit)}; '
                  'no recibido ${formatQuantity(l.rejectedQuantity, l.unit)}',
                ),
              const SizedBox(height: 8),
              const Text(
                'El backend registró el evento DELIVERED en cada lote (y DELIVERY_REJECTED privado si faltó cantidad). '
                'La entrega no transfiere la propiedad comercial.',
              ),
            ],
          ),
          Padding(
            padding: const EdgeInsets.all(12),
            child: FilledButton(onPressed: () => Navigator.pop(context), child: const Text('Volver al detalle')),
          ),
        ],
      ),
    );
  }
}
