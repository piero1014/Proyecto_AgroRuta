import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/formatters.dart';
import '../../../core/util/json_utils.dart';
import '../transport_models.dart';
import 'widgets.dart';

class _Line {
  _Line({required this.lotId, required this.lotCode, required this.unit, required double quantity, this.hint})
      : ctrl = TextEditingController(text: formatQuantity(quantity));

  final String lotId;
  final String lotCode;
  final String unit;
  final String? hint;
  final TextEditingController ctrl;

  double? get quantity => double.tryParse(ctrl.text.replaceAll(',', '.'));
}

/// D. Preparación de carga: `{ participantId, lots? }`. Si no se modifica, se envía sin `lots` y el
/// backend conserva la carga precargada desde el acuerdo comercial.
class PrepareScreen extends StatefulWidget {
  const PrepareScreen({super.key, required this.op});

  final TransportOperation op;

  @override
  State<PrepareScreen> createState() => _PrepareScreenState();
}

class _PrepareScreenState extends State<PrepareScreen> {
  final _s = AppServices.instance;
  late final List<_Line> _lines = [
    for (final l in widget.op.lots)
      _Line(lotId: l.lotId, lotCode: l.lotCode, unit: l.unit, quantity: l.quantity, hint: l.subLot ? 'sublote de ${l.rootLotCode}' : 'lote original'),
  ];
  late bool _keepPreloaded = widget.op.lots.isNotEmpty;
  final _lotIdCtrl = TextEditingController();
  bool _busy = false;
  TransportOperation? _result;

  double get _total => _lines.fold(0.0, (s, l) => s + (l.quantity ?? 0));

  Future<void> _addLot() async {
    final id = _lotIdCtrl.text.trim();
    if (!uuidPattern.hasMatch(id)) {
      showSnack(context, 'Ingresa el UUID del lote');
      return;
    }
    if (_lines.any((l) => l.lotId == id)) {
      showSnack(context, 'El lote ya está en la carga');
      return;
    }
    try {
      final lot = await _s.transport.getLot(id);
      setState(() {
        _lines.add(_Line(
            lotId: lot.id,
            lotCode: lot.code,
            unit: lot.unit,
            quantity: 0,
            hint: '${lot.productType} · físico ${formatQuantity(lot.availableQuantity + lot.committedQuantity, lot.unit)}'));
        _lotIdCtrl.clear();
      });
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    }
  }

  String? _validate() {
    if (_keepPreloaded) return null;
    if (_lines.isEmpty) return 'La carga debe incluir al menos un lote';
    for (final l in _lines) {
      final q = l.quantity;
      if (q == null || q <= 0) return 'Cantidad inválida en ${l.lotCode}';
      if (l.unit != widget.op.unit) return '${l.lotCode} está en ${l.unit}; la operación usa ${widget.op.unit}';
    }
    if (_total > widget.op.quantity + 1e-9) {
      return 'La carga (${formatQuantity(_total, widget.op.unit)}) supera lo acordado (${formatQuantity(widget.op.quantity, widget.op.unit)})';
    }
    return null;
  }

  Future<void> _submit() async {
    final err = _validate();
    if (err != null) {
      showSnack(context, err);
      return;
    }
    setState(() => _busy = true);
    try {
      final op = await _s.transport.prepare(
        widget.op.id,
        participantId: _s.session.participantId!,
        lots: _keepPreloaded ? null : _lines.map((l) => CargoLotInput(l.lotId, l.quantity!, l.unit)).toList(),
      );
      setState(() => _result = op);
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final r = _result;
    return Scaffold(
      appBar: AppBar(title: const Text('Preparar carga')),
      body: ListView(padding: const EdgeInsets.symmetric(vertical: 8), children: [
        if (r != null)
          Card(
            color: Colors.green.shade50,
            margin: const EdgeInsets.all(12),
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                const Text('Carga preparada', style: TextStyle(fontWeight: FontWeight.bold)),
                Text('Estado: ${r.status} · lista desde ${formatDateTime(r.readyAt)}'),
                Text('Lotes: ${lotsSummary(r.lots)}'),
                Text('Total: ${formatQuantity(r.cargoTotal, r.unit)} de ${formatQuantity(r.quantity, r.unit)} acordados'),
                Text('Acciones ahora: ${r.allowedActions.join(', ')}'),
                Align(alignment: Alignment.centerRight, child: TextButton(onPressed: () => Navigator.pop(context), child: const Text('Volver al detalle'))),
              ]),
            ),
          ),
        SectionCard(title: 'Operación', children: [
          InfoRow('Cantidad acordada', formatQuantity(widget.op.quantity, widget.op.unit)),
          InfoRow('Acuerdo comercial', widget.op.relatedCommercialAgreementId == null ? 'No vinculado' : 'Vinculado'),
        ]),
        if (widget.op.lots.isNotEmpty)
          SwitchListTile(
            title: const Text('Conservar la carga precargada'),
            subtitle: const Text('Se envía sin "lots"; el backend mantiene los lotes del acuerdo comercial.'),
            value: _keepPreloaded,
            onChanged: (v) => setState(() {
              _keepPreloaded = v;
              if (v) {
                // Al volver a la carga precargada se muestran de nuevo las cantidades del backend.
                _lines
                  ..removeWhere((l) => !widget.op.lots.any((c) => c.lotId == l.lotId))
                  ..forEach((l) => l.ctrl.text = formatQuantity(widget.op.lots.firstWhere((c) => c.lotId == l.lotId).quantity));
              }
            }),
          ),
        for (final l in _lines)
          ListTile(
            title: Text(l.lotCode),
            subtitle: Text(l.hint ?? ''),
            trailing: SizedBox(
              width: 140,
              child: TextField(
                controller: l.ctrl,
                enabled: !_keepPreloaded,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                decoration: InputDecoration(suffixText: unitLabel(l.unit), isDense: true),
                onChanged: (_) => setState(() {}),
              ),
            ),
          ),
        if (!_keepPreloaded) ...[
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: Text('Total en carga: ${formatQuantity(_total, widget.op.unit)} / ${formatQuantity(widget.op.quantity, widget.op.unit)}'),
          ),
          Padding(
            padding: const EdgeInsets.all(12),
            child: Row(children: [
              Expanded(child: TextField(controller: _lotIdCtrl, decoration: const InputDecoration(labelText: 'Agregar lote por id (UUID)', border: OutlineInputBorder()))),
              IconButton(onPressed: _addLot, icon: const Icon(Icons.add)),
            ]),
          ),
        ],
        Padding(
          padding: const EdgeInsets.all(12),
          child: FilledButton.icon(onPressed: _busy ? null : _submit, icon: const Icon(Icons.inventory_2), label: const Text('Preparar carga')),
        ),
      ]),
    );
  }
}
