import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/realtime/realtime_widgets.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/formatters.dart';
import '../../lots/lot_screens.dart';
import '../../participants/participant.dart';
import '../../settings/settings_screen.dart';
import '../transport_models.dart';
import 'create_operation_screen.dart';
import 'transport_detail_screen.dart';
import 'widgets.dart';

/// Confirma y cierra la sesión. Los puntos GPS pendientes se conservan y se envían al volver a ingresar.
Future<void> confirmLogout(BuildContext context) async {
  final s = AppServices.instance;
  final pending = s.tracking.pendingTotal;
  final ok = await showDialog<bool>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: const Text('Cerrar sesión'),
      content: Text(pending > 0
          ? 'Hay $pending punto(s) GPS sin sincronizar. Se conservan en el teléfono y se enviarán cuando vuelvas a ingresar.'
          : '¿Cerrar la sesión de ${s.session.user?.username ?? ''}?'),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancelar')),
        FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Cerrar sesión')),
      ],
    ),
  );
  if (ok == true) {
    if (context.mounted) Navigator.popUntil(context, (r) => r.isFirst);
    await s.session.logout();
  }
}

class _ListData {
  _ListData(this.operations, this.agreementsWithoutOperation);

  final List<TransportOperation> operations;
  final List<LogisticsAgreement> agreementsWithoutOperation;
}

/// A. Lista de servicios logísticos del participante: operaciones de transporte (como transportista
/// o contratante) y acuerdos logísticos activos que aún no tienen operación.
class TransportListScreen extends StatefulWidget {
  const TransportListScreen({super.key});

  @override
  State<TransportListScreen> createState() => _TransportListScreenState();
}

class _TransportListScreenState extends State<TransportListScreen> with RealtimeListener {
  final _s = AppServices.instance;
  String? _status;
  Future<_ListData>? _future;

  @override
  void initState() {
    super.initState();
    _reload();
    // Cambios de estado del transporte o nuevos acuerdos logísticos (ADR-046).
    listenRealtime((e) => e.isTransport || (e.eventType == 'negotiation.accepted' && e.str('market') == 'TRANSPORT'), (_) => _reload());
  }

  void _reload() => setState(() {
    _future = _load();
  });

  Future<_ListData> _load() async {
    final pid = _s.session.participantId!;
    if (_s.session.participant == null) await _s.session.load();
    final ops = (await _s.transport.listOperations(participantId: pid, status: _status)).content;
    final agreements = (await _s.transport.listLogisticsAgreements(participantId: pid, status: 'ACTIVE')).content;
    // Para saber si un acuerdo ya tiene operación se consulta sin filtro de estado.
    final allOps = _status == null ? ops : (await _s.transport.listOperations(participantId: pid)).content;
    final withOp = allOps.where((o) => o.status != TransportStatus.cancelled).map((o) => o.logisticsAgreementId).toSet();
    final pending = agreements.where((a) => a.carrier.participantId == pid && !withOp.contains(a.id)).toList();
    for (final o in ops) {
      await _s.directory.resolve(o.carrierParticipantId);
    }
    return _ListData(ops, pending);
  }

  Future<void> _open(Widget screen) async {
    await Navigator.push(context, MaterialPageRoute(builder: (_) => screen));
    _reload();
  }

  @override
  Widget build(BuildContext context) {
    final participant = _s.session.participant;
    return Scaffold(
      appBar: AppBar(
        title: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Transportes'),
            Text(
              participant == null
                  ? 'Participante ${shortId(_s.session.participantId)}'
                  : '${participant.displayName} · ${participant.capabilities.map(capabilityLabel).join(', ')}',
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
        ),
        actions: [
          ListenableBuilder(
            listenable: _s.tracking,
            builder: (_, _) => IconButton(
              tooltip: 'Sincronizar GPS (${_s.tracking.pendingTotal} pendientes)',
              onPressed: _s.tracking.syncing
                  ? null
                  : () async {
                      final r = await _s.tracking.syncNow();
                      if (context.mounted) {
                        showSnack(
                          context,
                          r.offline
                              ? 'Sin conexión: ${r.remaining} puntos siguen guardados en el teléfono'
                              : 'Sincronizados: ${r.sent} enviados, ${r.remaining} pendientes',
                        );
                      }
                    },
              icon: Badge(
                isLabelVisible: _s.tracking.pendingTotal > 0,
                label: Text('${_s.tracking.pendingTotal}'),
                child: Icon(_s.tracking.online == false ? Icons.cloud_off : Icons.cloud_sync),
              ),
            ),
          ),
          IconButton(
            tooltip: 'Lotes',
            icon: const Icon(Icons.inventory_2),
            onPressed: () => _open(const LotsScreen()),
          ),
          IconButton(
            tooltip: 'Cerrar sesión',
            icon: const Icon(Icons.logout),
            onPressed: () => confirmLogout(context),
          ),
          IconButton(tooltip: 'Configuración', icon: const Icon(Icons.settings), onPressed: () => _open(const SettingsScreen())),
        ],
      ),
      body: RefreshIndicator(
        onRefresh: () async {
          _reload();
          await _future;
        },
        child: FutureBuilder<_ListData>(
          future: _future,
          builder: (context, snap) {
            if (snap.connectionState != ConnectionState.done) return const Center(child: CircularProgressIndicator());
            if (snap.hasError) {
              return ListView(children: [ErrorPanel(error: snap.error!, onRetry: _reload)]);
            }
            final data = snap.data!;
            return ListView(
              padding: const EdgeInsets.only(bottom: 24),
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(12, 8, 12, 0),
                  child: DropdownButtonFormField<String?>(
                    isExpanded: true,
                    initialValue: _status,
                    decoration: const InputDecoration(labelText: 'Filtrar por estado', border: OutlineInputBorder(), isDense: true),
                    items: [
                      const DropdownMenuItem(value: null, child: Text('Todos')),
                      for (final s in TransportStatus.all) DropdownMenuItem(value: s, child: Text('${TransportStatus.label(s)} ($s)')),
                    ],
                    onChanged: (v) {
                      _status = v;
                      _reload();
                    },
                  ),
                ),
                if (data.agreementsWithoutOperation.isNotEmpty) ...[
                  const Padding(
                    padding: EdgeInsets.fromLTRB(16, 16, 16, 4),
                    child: Text('Acuerdos logísticos sin operación', style: TextStyle(fontWeight: FontWeight.bold)),
                  ),
                  for (final a in data.agreementsWithoutOperation)
                    Card(
                      margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
                      child: ListTile(
                        leading: const Icon(Icons.handshake),
                        title: Text(a.cargoDescription),
                        subtitle: Text(
                          '${a.pickupLocationDescription} → ${a.deliveryLocationDescription}\n'
                          '${formatQuantity(a.quantity, a.unit)} · servicio ${a.serviceDate ?? '—'}',
                        ),
                        isThreeLine: true,
                        trailing: const Icon(Icons.add_circle_outline),
                        onTap: () => _open(CreateOperationScreen(agreement: a)),
                      ),
                    ),
                ],
                const Padding(
                  padding: EdgeInsets.fromLTRB(16, 16, 16, 4),
                  child: Text('Operaciones de transporte', style: TextStyle(fontWeight: FontWeight.bold)),
                ),
                if (data.operations.isEmpty)
                  const Padding(padding: EdgeInsets.all(16), child: Text('No hay operaciones para este participante.')),
                for (final o in data.operations)
                  _OperationCard(
                    op: o,
                    onTap: () => _open(TransportDetailScreen(operationId: o.id)),
                  ),
              ],
            );
          },
        ),
      ),
    );
  }
}

class _OperationCard extends StatelessWidget {
  const _OperationCard({required this.op, required this.onTap});

  final TransportOperation op;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final s = AppServices.instance;
    final carrier = s.directory.cached(op.carrierParticipantId)?.displayName ?? shortId(op.carrierParticipantId);
    final date = op.startedAt ?? op.plannedPickupAt ?? op.createdAt;
    final role = op.isCarrier(s.session.participantId) ? 'Transportista' : 'Contratante/receptor';
    return Card(
      margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  StatusChip(op.status),
                  const Spacer(),
                  if (s.tracking.isTracking(op.id)) const Icon(Icons.gps_fixed, color: Colors.green, size: 18),
                  Text(role, style: Theme.of(context).textTheme.bodySmall),
                ],
              ),
              const SizedBox(height: 6),
              Text('${op.origin} → ${op.destination}', style: Theme.of(context).textTheme.titleSmall),
              Text('${op.cargoDescription} · ${formatQuantity(op.quantity, op.unit)}'),
              Text('Fecha: ${formatDateTime(date)}'),
              Text('Transportista: $carrier'),
              Text('Vehículo: ${op.vehicle == null ? 'sin asignar' : '${op.vehicle!.plate} (${op.vehicle!.vehicleType})'}'),
              Text('Lotes: ${lotsSummary(op.lots)}', maxLines: 2, overflow: TextOverflow.ellipsis),
            ],
          ),
        ),
      ),
    );
  }
}
