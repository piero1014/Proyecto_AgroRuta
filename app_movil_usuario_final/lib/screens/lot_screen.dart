import 'package:flutter/material.dart';

import '../core/public_api.dart';
import '../core/public_traceability.dart';

/// Ficha pública del lote. Solo muestra los campos de PublicTraceability (§3); no hay precios,
/// contactos, coordenadas, recorrido GPS ni datos de negociación.
class LotScreen extends StatefulWidget {
  const LotScreen({super.key, required this.api, required this.token});

  final PublicTraceabilityApi api;
  final String token;

  @override
  State<LotScreen> createState() => _LotScreenState();
}

class _LotScreenState extends State<LotScreen> {
  late Future<PublicTraceability> _future;

  @override
  void initState() {
    super.initState();
    _future = widget.api.fetch(widget.token);
  }

  void _retry() => setState(() => _future = widget.api.fetch(widget.token));

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Trazabilidad del producto')),
      body: FutureBuilder<PublicTraceability>(
        future: _future,
        builder: (context, snap) {
          if (snap.connectionState != ConnectionState.done) {
            return const Center(child: Column(mainAxisSize: MainAxisSize.min, children: [CircularProgressIndicator(), SizedBox(height: 12), Text('Consultando…')]));
          }
          if (snap.hasError) return _ErrorView(error: snap.error!, onRetry: _retry);
          return _LotView(data: snap.data!);
        },
      ),
    );
  }
}

class _ErrorView extends StatelessWidget {
  const _ErrorView({required this.error, required this.onRetry});

  final Object error;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final notFound = error is NotFoundFailure;
    final message = error is LookupFailure ? (error as LookupFailure).message : 'Ocurrió un error inesperado: $error';
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(notFound ? Icons.search_off : Icons.cloud_off, size: 64, color: Theme.of(context).colorScheme.error),
            const SizedBox(height: 12),
            Text(notFound ? 'Código no encontrado' : 'No se pudo consultar', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: 8),
            Text(message, textAlign: TextAlign.center),
            const SizedBox(height: 16),
            if (!notFound) FilledButton(onPressed: onRetry, child: const Text('Reintentar')),
            TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Volver')),
          ],
        ),
      ),
    );
  }
}

class _LotView extends StatelessWidget {
  const _LotView({required this.data});

  final PublicTraceability data;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final g = data.genealogy;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        Text('${productLabel(data.productType)}${data.variety != null ? ' · ${data.variety}' : ''}', style: theme.textTheme.headlineSmall),
        Text('Lote ${data.lotCode}', style: theme.textTheme.bodyMedium?.copyWith(fontFamily: 'monospace', color: theme.colorScheme.outline)),
        const SizedBox(height: 12),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                _Row('Productor', data.producerName),
                _Row('Origen', data.originLocation),
                _Row('Producción', formatDate(data.productionDate)),
                _Row('Cosecha', formatDate(data.harvestDate)),
                _Row('Cantidad del lote', formatQuantity(data.quantity, data.unit)),
                if (g != null && g.isSubLot)
                  _Row('Procedencia', 'Parte del lote original ${g.originalLotCode}${g.lineage.length > 1 ? ' (${g.lineage.join(' → ')})' : ''}'),
                _Row('Última actualización', formatInstant(data.lastUpdatedAt)),
              ],
            ),
          ),
        ),
        const SizedBox(height: 16),
        Text('Historia del lote', style: theme.textTheme.titleMedium),
        const SizedBox(height: 8),
        if (data.events.isEmpty) const Text('Aún no hay eventos públicos.'),
        for (final e in data.events) _EventTile(event: e, ownLotCode: data.lotCode),
        const SizedBox(height: 16),
        Card(
          color: theme.colorScheme.surfaceContainerHighest,
          child: const Padding(
            padding: EdgeInsets.all(12),
            child: Text(
              'Condiciones ambientales: no se publican en esta versión. Cuando se publiquen indicarán su fuente '
              '(sensor, lectura manual o estimación meteorológica) y su fecha; una estimación meteorológica no es la '
              'temperatura del producto. Ningún dato de esta ficha afirma la inocuidad del producto.',
            ),
          ),
        ),
      ],
    );
  }
}

class _Row extends StatelessWidget {
  const _Row(this.label, this.value);

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(width: 130, child: Text(label, style: TextStyle(color: Theme.of(context).colorScheme.outline))),
          Expanded(child: Text(value)),
        ],
      ),
    );
  }
}

class _EventTile extends StatelessWidget {
  const _EventTile({required this.event, required this.ownLotCode});

  final PublicEvent event;
  final String ownLotCode;

  @override
  Widget build(BuildContext context) {
    final route = event.fromLocationDescription != null && event.toLocationDescription != null
        ? '${event.fromLocationDescription} → ${event.toLocationDescription}'
        : event.locationDescription;
    final fromAncestor = event.lotCode != null && event.lotCode != ownLotCode;
    return ListTile(
      contentPadding: EdgeInsets.zero,
      leading: Icon(Icons.circle, size: 14, color: Theme.of(context).colorScheme.primary),
      minLeadingWidth: 14,
      title: Text(eventLabel(event.type) + (fromAncestor ? ' · lote ${event.lotCode}' : '')),
      subtitle: Text([formatInstant(event.occurredAt), event.description, if (route != null && route.isNotEmpty) route].join('\n')),
      isThreeLine: true,
    );
  }
}
