import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../../core/ui/error_presenter.dart';
import '../../core/util/formatters.dart';
import '../transport/screens/widgets.dart';
import '../transport/transport_models.dart';
import 'tracking_models.dart';

/// Última ubicación (por instante de captura, criterio del backend), historial con filtro temporal
/// y la cola local de puntos del teléfono.
class TrackingScreen extends StatefulWidget {
  const TrackingScreen({super.key, required this.op});

  final TransportOperation op;

  @override
  State<TrackingScreen> createState() => _TrackingScreenState();
}

class _TrackingScreenState extends State<TrackingScreen> with SingleTickerProviderStateMixin {
  final _s = AppServices.instance;
  late final _tabs = TabController(length: 2, vsync: this);
  DateTime? _from;
  DateTime? _to;
  int _page = 0;
  Future<(TrackingPoint?, PageResult<TrackingPoint>)>? _remote;
  Future<List<LocalTrackingPoint>>? _local;

  @override
  void initState() {
    super.initState();
    _reload();
  }

  void _reload() => setState(() {
        _remote = _loadRemote();
        _local = _s.tracking.store.all(widget.op.id);
      });

  Future<(TrackingPoint?, PageResult<TrackingPoint>)> _loadRemote() async {
    final latest = await _s.trackingApi.latest(widget.op.id);
    final page = await _s.trackingApi.history(widget.op.id, from: _from, to: _to, page: _page, size: 50);
    return (latest, page);
  }

  Future<DateTime?> _pick(DateTime? initial) async {
    final base = initial ?? widget.op.startedAt?.toLocal() ?? DateTime.now();
    final d = await showDatePicker(context: context, firstDate: DateTime(2025), lastDate: DateTime.now().add(const Duration(days: 1)), initialDate: base);
    if (d == null || !mounted) return null;
    final t = await showTimePicker(context: context, initialTime: TimeOfDay.fromDateTime(base));
    if (t == null) return null;
    return DateTime(d.year, d.month, d.day, t.hour, t.minute);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text('Recorrido GPS'),
        actions: [
          IconButton(
            tooltip: 'Sincronizar',
            icon: const Icon(Icons.sync),
            onPressed: () async {
              final r = await _s.tracking.syncNow();
              if (!context.mounted) return;
              showSnack(context, r.offline ? 'Sin conexión: los puntos siguen en el teléfono' : 'Enviados ${r.sent}: aceptados ${r.accepted}, duplicados ${r.duplicates}, rechazados ${r.rejected}');
              _reload();
            },
          ),
          IconButton(onPressed: _reload, icon: const Icon(Icons.refresh)),
        ],
        bottom: TabBar(controller: _tabs, tabs: const [Tab(text: 'Backend'), Tab(text: 'En el teléfono')]),
      ),
      body: TabBarView(controller: _tabs, children: [_remoteTab(), _localTab()]),
    );
  }

  Widget _remoteTab() => FutureBuilder<(TrackingPoint?, PageResult<TrackingPoint>)>(
        future: _remote,
        builder: (context, snap) {
          if (snap.connectionState != ConnectionState.done) return const Center(child: CircularProgressIndicator());
          if (snap.hasError) return ListView(children: [ErrorPanel(error: snap.error!, onRetry: _reload)]);
          final (latest, page) = snap.data!;
          return ListView(children: [
            SectionCard(title: 'Última ubicación (por hora de captura)', children: [
              if (latest == null) const Text('Aún no hay posiciones registradas en el backend.'),
              if (latest != null) ...[
                InfoRow('Posición', '${latest.latitude.toStringAsFixed(6)}, ${latest.longitude.toStringAsFixed(6)}'),
                InfoRow('Capturada', formatDateTime(latest.capturedAt)),
                InfoRow('Recibida', formatDateTime(latest.receivedAt)),
                InfoRow('Precisión', latest.gpsAccuracyMeters == null ? null : '±${latest.gpsAccuracyMeters!.toStringAsFixed(1)} m'),
                InfoRow('Velocidad', latest.speed == null ? null : '${latest.speed!.toStringAsFixed(1)} m/s'),
                InfoRow('Fuente', latest.source),
              ],
            ]),
            SectionCard(title: 'Filtro temporal (sobre hora de captura)', children: [
              Wrap(spacing: 8, runSpacing: 4, children: [
                OutlinedButton(
                    onPressed: () async {
                      final v = await _pick(_from);
                      if (v != null) setState(() => _from = v);
                    },
                    child: Text('Desde: ${_from == null ? '—' : formatDateTime(_from)}')),
                OutlinedButton(
                    onPressed: () async {
                      final v = await _pick(_to);
                      if (v != null) setState(() => _to = v);
                    },
                    child: Text('Hasta: ${_to == null ? '—' : formatDateTime(_to)}')),
                FilledButton(
                    onPressed: () {
                      _page = 0;
                      _reload();
                    },
                    child: const Text('Aplicar')),
                TextButton(
                    onPressed: () {
                      _from = null;
                      _to = null;
                      _page = 0;
                      _reload();
                    },
                    child: const Text('Limpiar')),
              ]),
            ]),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
              child: Row(children: [
                Expanded(child: Text('${page.totalElements} punto(s) · página ${page.page + 1} de ${page.totalPages == 0 ? 1 : page.totalPages}')),
                IconButton(
                    onPressed: page.page > 0
                        ? () {
                            _page--;
                            _reload();
                          }
                        : null,
                    icon: const Icon(Icons.chevron_left)),
                IconButton(
                    onPressed: page.page + 1 < page.totalPages
                        ? () {
                            _page++;
                            _reload();
                          }
                        : null,
                    icon: const Icon(Icons.chevron_right)),
              ]),
            ),
            for (final p in page.content)
              ListTile(
                dense: true,
                leading: const Icon(Icons.place),
                title: Text('${p.latitude.toStringAsFixed(5)}, ${p.longitude.toStringAsFixed(5)}  ±${p.gpsAccuracyMeters?.toStringAsFixed(0) ?? '?'} m'),
                subtitle: Text('Captura ${formatDateTime(p.capturedAt)} · recepción ${formatDateTime(p.receivedAt)}'),
              ),
          ]);
        },
      );

  Widget _localTab() => FutureBuilder<List<LocalTrackingPoint>>(
        future: _local,
        builder: (context, snap) {
          if (snap.connectionState != ConnectionState.done) return const Center(child: CircularProgressIndicator());
          if (snap.hasError) return ListView(children: [ErrorPanel(error: snap.error!)]);
          final list = snap.data!;
          if (list.isEmpty) return const Center(child: Text('Este teléfono no capturó puntos para este transporte.'));
          return ListView.builder(
            itemCount: list.length,
            itemBuilder: (_, i) {
              final p = list[i];
              final (icon, color, label) = switch (p.status) {
                LocalPointStatus.synced => (Icons.cloud_done, Colors.green, 'Sincronizado ${formatDateTime(p.syncedAt)}'),
                LocalPointStatus.rejected => (Icons.report, Colors.red, 'Rechazado: ${p.lastError}'),
                _ => (Icons.cloud_upload, Colors.orange, 'Pendiente (${p.attempts} intento(s))${p.lastError == null ? '' : ' · ${p.lastError}'}'),
              };
              return ListTile(
                dense: true,
                leading: Icon(icon, color: color),
                title: Text('${p.latitude.toStringAsFixed(5)}, ${p.longitude.toStringAsFixed(5)}  ±${p.gpsAccuracyMeters?.toStringAsFixed(0) ?? '?'} m'),
                subtitle: Text('Captura ${formatDateTime(p.capturedAt)}\n$label\nclientPointId ${p.clientPointId}'),
                isThreeLine: true,
              );
            },
          );
        },
      );
}
