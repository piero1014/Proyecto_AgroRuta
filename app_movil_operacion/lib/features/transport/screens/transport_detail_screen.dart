import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/api/api_exception.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/formatters.dart';
import '../../environment/environment_screen.dart';
import '../../tracking/pending_points_store.dart';
import '../../tracking/tracking_models.dart';
import '../../tracking/tracking_screen.dart';
import '../transport_models.dart';
import 'assign_screen.dart';
import 'delivery_screen.dart';
import 'prepare_screen.dart';
import 'widgets.dart';

class _Detail {
  _Detail(this.op, this.agreement, this.delivery, this.latest, this.counts);

  final TransportOperation op;
  final LogisticsAgreement? agreement;
  final Delivery? delivery;
  final TrackingPoint? latest;
  final PointCounts counts;
}

/// B. Detalle del transporte y acciones C–H. Los botones se habilitan con `allowedActions` del
/// backend y con el rol del participante activo (transportista / receptor / contratante).
class TransportDetailScreen extends StatefulWidget {
  const TransportDetailScreen({super.key, required this.operationId});

  final String operationId;

  @override
  State<TransportDetailScreen> createState() => _TransportDetailScreenState();
}

class _TransportDetailScreenState extends State<TransportDetailScreen> {
  final _s = AppServices.instance;
  Future<_Detail>? _future;
  bool _busy = false;

  String get _pid => _s.session.participantId!;

  @override
  void initState() {
    super.initState();
    _reload();
  }

  void _reload() => setState(() {
        _future = _load();
      });

  Future<_Detail> _load() async {
    final op = await _s.transport.getOperation(widget.operationId);
    LogisticsAgreement? agreement;
    Delivery? delivery;
    TrackingPoint? latest;
    try {
      agreement = await _s.transport.getLogisticsAgreement(op.logisticsAgreementId);
    } on ApiException {
      agreement = null;
    }
    if (op.status == TransportStatus.delivered || op.status == TransportStatus.completed) {
      try {
        delivery = await _s.transport.getDelivery(op.id);
      } on ApiException catch (e) {
        if (e.code != 'DELIVERY_NOT_FOUND') rethrow;
      }
    }
    if (op.startedAt != null) latest = await _s.trackingApi.latest(op.id);
    await _s.directory.resolve(op.carrierParticipantId);
    await _s.directory.resolve(op.shipperParticipantId);
    final counts = await _s.tracking.store.counts(op.id);
    return _Detail(op, agreement, delivery, latest, counts);
  }

  /// Ejecuta una acción; ante un error de estado o concurrencia se recarga desde el backend para que
  /// la interfaz vuelva a ser consistente.
  Future<void> _run(Future<void> Function() action, {String? success}) async {
    setState(() => _busy = true);
    try {
      await action();
      if (success != null && mounted) showSnack(context, success);
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) {
        setState(() => _busy = false);
        _reload();
      }
    }
  }

  Future<bool> _confirm(String title, String text) async =>
      await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: Text(title),
          content: Text(text),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancelar')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Confirmar')),
          ],
        ),
      ) ??
      false;

  Future<void> _start(TransportOperation op) async {
    if (!await _confirm('Iniciar transporte',
        'Se registrará la salida (evento DISPATCHED en cada lote) y comenzará la captura GPS cada ${op.trackingIntervalMinutes} min.')) {
      return;
    }
    await _run(() async {
      final started = await _s.transport.start(op.id, participantId: _pid);
      try {
        await _s.tracking.startTracking(started.id, started.trackingIntervalMinutes, startedAt: started.startedAt);
      } catch (e) {
        if (mounted) await showErrorDialog(context, e);
      }
    }, success: 'Transporte iniciado: captura GPS activa');
  }

  Future<void> _arrive(TransportOperation op) async {
    if (!await _confirm('Registrar llegada', 'Se detendrá la captura GPS y se registrará la llegada (evento MOVED origen → destino).')) return;
    await _run(() async {
      final wasTracking = _s.tracking.isTracking(op.id);
      if (wasTracking) await _s.tracking.stopTracking();
      // Antes de la llegada se intenta subir lo pendiente; si no hay red, quedan en cola y el backend
      // los acepta luego (puntos del viaje sincronizados tarde).
      final sync = await _s.tracking.sync.syncOperation(op.id);
      try {
        await _s.transport.arrive(op.id, participantId: _pid);
      } catch (_) {
        if (wasTracking) await _s.tracking.startTracking(op.id, op.trackingIntervalMinutes, startedAt: op.startedAt);
        rethrow;
      }
      if (sync.remaining > 0 && mounted) {
        showSnack(context, 'Llegada registrada. ${sync.remaining} punto(s) GPS siguen pendientes y se sincronizarán al haber conexión.');
      }
    }, success: 'Llegada registrada');
  }

  Future<void> _complete(TransportOperation op) async {
    if (!await _confirm('Finalizar transporte', 'La operación pasará a COMPLETED (estado terminal).')) return;
    await _run(() => _s.transport.complete(op.id, participantId: _pid), success: 'Transporte completado');
  }

  Future<void> _cancel(TransportOperation op) async {
    final ctrl = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Cancelar transporte'),
        content: TextField(controller: ctrl, decoration: const InputDecoration(labelText: 'Motivo (opcional)')),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Volver')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Cancelar transporte')),
        ],
      ),
    );
    if (ok != true) return;
    await _run(() => _s.transport.cancel(op.id, participantId: _pid, reason: ctrl.text), success: 'Transporte cancelado');
  }

  Future<void> _push(Widget screen) async {
    await Navigator.push(context, MaterialPageRoute(builder: (_) => screen));
    _reload();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Detalle del transporte'), actions: [
        IconButton(onPressed: _reload, icon: const Icon(Icons.refresh), tooltip: 'Recargar'),
      ]),
      body: FutureBuilder<_Detail>(
        future: _future,
        builder: (context, snap) {
          if (snap.connectionState != ConnectionState.done && !snap.hasData) return const Center(child: CircularProgressIndicator());
          if (snap.hasError) return ListView(children: [ErrorPanel(error: snap.error!, onRetry: _reload)]);
          final d = snap.data!;
          return Stack(children: [
            RefreshIndicator(
              onRefresh: () async {
                _reload();
                await _future;
              },
              child: ListView(padding: const EdgeInsets.only(bottom: 32), children: [
                _header(d.op),
                if (d.op.status == TransportStatus.inTransit) _activePanel(d),
                _actions(d.op),
                _agreementCard(d.op, d.agreement),
                _cargoCard(d.op),
                _vehicleCard(d.op),
                _milestonesCard(d.op),
                _trackingCard(d),
                if (d.delivery != null) _deliveryCard(d.delivery!),
              ]),
            ),
            if (_busy) const Positioned.fill(child: ColoredBox(color: Color(0x33000000), child: Center(child: CircularProgressIndicator()))),
          ]);
        },
      ),
    );
  }

  Widget _header(TransportOperation op) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          StatusChip(op.status),
          const SizedBox(height: 8),
          Text('${op.origin} → ${op.destination}', style: Theme.of(context).textTheme.titleLarge),
          Text('${op.cargoDescription} · ${formatQuantity(op.quantity, op.unit)}'),
          Text('Tu rol: ${op.isCarrier(_pid) ? 'transportista' : (op.shipperParticipantId == _pid ? 'contratante' : 'otro participante')}',
              style: Theme.of(context).textTheme.bodySmall),
        ]),
      );

  /// Modo de transporte activo (E).
  Widget _activePanel(_Detail d) => ListenableBuilder(
        listenable: _s.tracking,
        builder: (context, _) {
          final t = _s.tracking;
          final tracking = t.isTracking(d.op.id);
          return Card(
            color: tracking ? Colors.green.shade50 : Colors.orange.shade50,
            margin: const EdgeInsets.all(12),
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Row(children: [
                  Icon(tracking ? Icons.gps_fixed : Icons.gps_off, color: tracking ? Colors.green : Colors.orange),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(tracking ? 'TRANSPORTE ACTIVO — capturando GPS cada ${t.intervalMinutes} min' : 'En tránsito, pero este teléfono no está capturando GPS',
                        style: const TextStyle(fontWeight: FontWeight.bold)),
                  ),
                ]),
                if (tracking) ...[
                  Text('Última lectura local: ${t.lastFix == null ? '—' : '${t.lastFix!.latitude.toStringAsFixed(5)}, ${t.lastFix!.longitude.toStringAsFixed(5)} '
                      '(±${t.lastFix!.accuracyMeters?.toStringAsFixed(0) ?? '?'} m) ${formatDateTime(t.lastFix!.capturedAt)}'}'),
                  Text('Pendientes de sincronizar (todas las operaciones): ${t.pendingTotal}'),
                  Text('Conexión: ${t.online == null ? 'desconocida' : (t.online! ? 'en línea' : 'sin conexión — guardando en el teléfono')}'),
                  if (t.lastSync != null)
                    Text('Última sincronización ${formatDateTime(t.lastSync!.at)}: enviados ${t.lastSync!.sent}, aceptados ${t.lastSync!.accepted}, '
                        'duplicados ${t.lastSync!.duplicates}, rechazados ${t.lastSync!.rejected}${t.lastSync!.offline ? ' (sin conexión)' : ''}'),
                ],
                if (t.captureError != null) Text(t.captureError!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
                const SizedBox(height: 8),
                Wrap(spacing: 8, runSpacing: 4, children: [
                  if (tracking) FilledButton.tonalIcon(onPressed: t.captureNow, icon: const Icon(Icons.my_location), label: const Text('Capturar ahora')),
                  if (!tracking && d.op.isCarrier(_pid))
                    FilledButton.icon(
                      onPressed: () async {
                        try {
                          await t.startTracking(d.op.id, d.op.trackingIntervalMinutes, startedAt: d.op.startedAt);
                        } catch (e) {
                          if (context.mounted) await showErrorDialog(context, e);
                        }
                      },
                      icon: const Icon(Icons.play_arrow),
                      label: const Text('Reanudar captura GPS'),
                    ),
                  OutlinedButton.icon(
                    onPressed: t.syncing
                        ? null
                        : () async {
                            await t.syncNow();
                            _reload();
                          },
                    icon: const Icon(Icons.sync),
                    label: const Text('Sincronizar'),
                  ),
                ]),
              ]),
            ),
          );
        },
      );

  Widget _actions(TransportOperation op) {
    final carrier = op.isCarrier(_pid);
    final party = carrier || op.shipperParticipantId == _pid;
    Widget btn(String action, String label, IconData icon, VoidCallback onPressed, {bool allowedRole = true, String? roleHint}) {
      final enabled = !_busy && op.allows(action) && allowedRole;
      return Tooltip(
        message: !op.allows(action)
            ? 'No permitido en estado ${op.status}'
            : (!allowedRole ? (roleHint ?? 'No corresponde al participante activo') : label),
        child: FilledButton.tonalIcon(onPressed: enabled ? onPressed : null, icon: Icon(icon), label: Text(label)),
      );
    }

    return SectionCard(title: 'Acciones', children: [
      Text('Permitidas por el backend: ${op.allowedActions.isEmpty ? 'ninguna (estado terminal)' : op.allowedActions.join(', ')}',
          style: Theme.of(context).textTheme.bodySmall),
      const SizedBox(height: 8),
      Wrap(spacing: 8, runSpacing: 8, children: [
        btn(TransportAction.assign, 'Asignar vehículo', Icons.local_shipping, () => _push(AssignScreen(op: op)),
            allowedRole: carrier, roleHint: 'Solo el transportista'),
        btn(TransportAction.prepare, 'Preparar carga', Icons.inventory_2, () => _push(PrepareScreen(op: op)),
            allowedRole: carrier, roleHint: 'Solo el transportista'),
        btn(TransportAction.start, 'Iniciar', Icons.play_arrow, () => _start(op), allowedRole: carrier, roleHint: 'Solo el transportista'),
        btn(TransportAction.arrive, 'Registrar llegada', Icons.flag, () => _arrive(op), allowedRole: carrier, roleHint: 'Solo el transportista'),
        btn(TransportAction.confirmDelivery, 'Confirmar entrega', Icons.fact_check, () => _push(DeliveryScreen(op: op))),
        btn(TransportAction.complete, 'Finalizar', Icons.done_all, () => _complete(op), allowedRole: carrier, roleHint: 'Solo el transportista'),
        btn(TransportAction.cancel, 'Cancelar', Icons.cancel, () => _cancel(op), allowedRole: party, roleHint: 'Solo transportista o contratante'),
        if (op.startedAt != null)
          OutlinedButton.icon(
            onPressed: () => _push(EnvironmentScreen(op: op)),
            icon: const Icon(Icons.thermostat),
            label: const Text('Observaciones ambientales'),
          ),
      ]),
      if (op.status == TransportStatus.arrived)
        const Padding(
          padding: EdgeInsets.only(top: 8),
          child: Text('La entrega la confirma el receptor (contratante o comprador del acuerdo comercial). '
              'El receptor la confirma desde su propia cuenta.'),
        ),
    ]);
  }

  Widget _agreementCard(TransportOperation op, LogisticsAgreement? a) => SectionCard(title: 'Acuerdo logístico', children: [
        InfoRow('Id', op.logisticsAgreementId),
        if (a != null) ...[
          InfoRow('Estado', a.status),
          InfoRow('Fecha de servicio', a.serviceDate),
          InfoRow('Refrigeración', a.refrigerationRequired ? 'Requerida' : 'No'),
          InfoRow('Importe (informativo)', a.totalAmount == null ? null : '${a.totalAmount} ${a.currency ?? ''}'),
        ],
        InfoRow('Transportista', _s.directory.cached(op.carrierParticipantId)?.displayName ?? op.carrierParticipantId),
        InfoRow('Contratante', _s.directory.cached(op.shipperParticipantId)?.displayName ?? op.shipperParticipantId),
        InfoRow('Acuerdo comercial', op.relatedCommercialAgreementId ?? 'No vinculado'),
      ]);

  Widget _cargoCard(TransportOperation op) => SectionCard(title: 'Carga (lotes transportados)', children: [
        InfoRow('Cantidad acordada', formatQuantity(op.quantity, op.unit)),
        InfoRow('Total en carga', formatQuantity(op.cargoTotal, op.unit)),
        if (op.lots.isEmpty) const Text('Aún no hay lotes en la carga (se definen al preparar).'),
        for (final l in op.lots)
          ListTile(
            dense: true,
            contentPadding: EdgeInsets.zero,
            leading: Icon(l.subLot ? Icons.call_split : Icons.inventory),
            title: Text('${l.lotCode} · ${formatQuantity(l.quantity, l.unit)}'),
            subtitle: Text(l.subLot ? 'Sublote del lote original ${l.rootLotCode}' : 'Lote original'),
          ),
      ]);

  Widget _vehicleCard(TransportOperation op) => SectionCard(title: 'Vehículo y conductor', children: [
        InfoRow('Placa', op.vehicle?.plate),
        InfoRow('Tipo', op.vehicle?.vehicleType),
        InfoRow('Descripción', op.vehicle?.description),
        InfoRow('Conductor', op.driverName),
      ]);

  Widget _milestonesCard(TransportOperation op) => SectionCard(title: 'Hitos', children: [
        InfoRow('Creada', formatDateTime(op.createdAt)),
        InfoRow('Recojo planificado', formatDateTime(op.plannedPickupAt)),
        InfoRow('Entrega planificada', formatDateTime(op.plannedDeliveryAt)),
        InfoRow('Asignada', formatDateTime(op.assignedAt)),
        InfoRow('Lista', formatDateTime(op.readyAt)),
        InfoRow('Iniciada', formatDateTime(op.startedAt)),
        InfoRow('Llegada', formatDateTime(op.arrivedAt)),
        InfoRow('Entregada', formatDateTime(op.deliveredAt)),
        InfoRow('Completada', formatDateTime(op.completedAt)),
        if (op.cancelledAt != null) InfoRow('Cancelada', '${formatDateTime(op.cancelledAt)} ${op.cancelReason ?? ''}'),
      ]);

  Widget _trackingCard(_Detail d) => SectionCard(
        title: 'Seguimiento GPS',
        trailing: TextButton(onPressed: () => _push(TrackingScreen(op: d.op)), child: const Text('Ver recorrido')),
        children: [
          InfoRow('Intervalo (backend)', '${d.op.trackingIntervalMinutes} min'),
          InfoRow('En el teléfono', '${d.counts.total} puntos: ${d.counts.synced} sincronizados, ${d.counts.pending} pendientes, ${d.counts.rejected} rechazados'),
          if (d.op.startedAt == null) const Text('El seguimiento comienza al iniciar el transporte.'),
          if (d.op.startedAt != null && d.latest == null) const Text('El backend aún no tiene posiciones de este transporte.'),
          if (d.latest != null) ...[
            InfoRow('Última ubicación', '${d.latest!.latitude.toStringAsFixed(5)}, ${d.latest!.longitude.toStringAsFixed(5)}'),
            InfoRow('Capturada', formatDateTime(d.latest!.capturedAt)),
            InfoRow('Recibida', formatDateTime(d.latest!.receivedAt)),
            InfoRow('Precisión', d.latest!.gpsAccuracyMeters == null ? null : '±${d.latest!.gpsAccuracyMeters!.toStringAsFixed(0)} m'),
          ],
        ],
      );

  Widget _deliveryCard(Delivery dl) {
    final transported = dl.lots.fold(0.0, (s, l) => s + l.transportedQuantity);
    final delivered = dl.lots.fold(0.0, (s, l) => s + l.deliveredQuantity);
    final unit = dl.lots.isEmpty ? null : dl.lots.first.unit;
    return SectionCard(title: 'Entrega', children: [
      InfoRow('Estado de recepción', '${ReceptionStatus.label(dl.receptionStatus)} (${dl.receptionStatus})'),
      InfoRow('Receptor', '${_s.directory.cached(dl.receiver.participantId)?.displayName ?? dl.receiver.participantId} (${dl.receiver.capability})'),
      InfoRow('Entregada', formatDateTime(dl.deliveredAt)),
      InfoRow('Registrada', formatDateTime(dl.recordedAt)),
      InfoRow('Observaciones', dl.observations),
      InfoRow('Transportado', formatQuantity(transported, unit)),
      InfoRow('Entregado', formatQuantity(delivered, unit)),
      InfoRow('Diferencia', formatQuantity(transported - delivered, unit)),
      for (final l in dl.lots)
        Text('• ${l.lotCode}: transportado ${formatQuantity(l.transportedQuantity, l.unit)}, entregado ${formatQuantity(l.deliveredQuantity, l.unit)}, '
            'no recibido ${formatQuantity(l.rejectedQuantity, l.unit)}'),
    ]);
  }
}
