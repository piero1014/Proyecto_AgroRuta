import 'package:flutter/material.dart';

import '../../../core/util/formatters.dart';
import '../transport_models.dart';

class StatusChip extends StatelessWidget {
  const StatusChip(this.status, {super.key});

  final String status;

  Color _color(ColorScheme c) => switch (status) {
        TransportStatus.inTransit => Colors.green.shade600,
        TransportStatus.arrived || TransportStatus.delivered => Colors.blue.shade600,
        TransportStatus.completed => Colors.grey.shade700,
        TransportStatus.cancelled => c.error,
        TransportStatus.ready => Colors.orange.shade700,
        _ => Colors.blueGrey,
      };

  @override
  Widget build(BuildContext context) {
    final color = _color(Theme.of(context).colorScheme);
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(color: color.withValues(alpha: 0.12), borderRadius: BorderRadius.circular(12), border: Border.all(color: color)),
      child: Text('${TransportStatus.label(status)} · $status', style: TextStyle(color: color, fontSize: 12, fontWeight: FontWeight.w600)),
    );
  }
}

class InfoRow extends StatelessWidget {
  const InfoRow(this.label, this.value, {super.key});

  final String label;
  final String? value;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 2),
        child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          SizedBox(width: 130, child: Text(label, style: Theme.of(context).textTheme.bodySmall)),
          Expanded(child: Text(value == null || value!.isEmpty ? '—' : value!)),
        ]),
      );
}

class SectionCard extends StatelessWidget {
  const SectionCard({super.key, required this.title, required this.children, this.trailing});

  final String title;
  final List<Widget> children;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) => Card(
        margin: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Row(children: [
              Expanded(child: Text(title, style: Theme.of(context).textTheme.titleMedium)),
              ?trailing,
            ]),
            const SizedBox(height: 6),
            ...children,
          ]),
        ),
      );
}

String lotsSummary(List<CargoLot> lots) => lots.isEmpty
    ? 'Sin lotes asignados'
    : lots.map((l) => '${l.lotCode} (${formatQuantity(l.quantity, l.unit)})').join(', ');
