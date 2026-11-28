import 'package:flutter/material.dart';

import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/ui/components.dart';
import '../../../core/util/catalog.dart';
import '../../../core/util/formatters.dart';
import '../../../core/util/json_utils.dart';

/// Propuesta que arma el usuario (cotización inicial o contraoferta).
class ProposalInput {
  ProposalInput({required this.quantity, required this.unitPrice, this.pricingBasis, this.message});

  final double quantity;
  final double unitPrice;
  final String? pricingBasis;
  final String? message;
}

/// Hoja inferior para proponer cantidad y precio. Calcula el total como lo hará el backend
/// (PER_UNIT: cantidad × precio; FLAT: el precio es el total).
Future<ProposalInput?> showProposalSheet(
  BuildContext context, {
  required String title,
  required String unit,
  required String currency,
  required double maxQuantity,
  double? initialQuantity,
  double? initialPrice,
  String? suggestedPriceLabel,
  bool priceLocked = false,
  bool transport = false,
  String pricingBasis = 'PER_UNIT',
  bool quantityLocked = false,
  String submitLabel = 'Enviar propuesta',
}) =>
    showModalBottomSheet<ProposalInput>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      backgroundColor: AppColors.white,
      builder: (_) => _ProposalSheet(
        title: title,
        unit: unit,
        currency: currency,
        maxQuantity: maxQuantity,
        initialQuantity: initialQuantity,
        initialPrice: initialPrice,
        suggestedPriceLabel: suggestedPriceLabel,
        priceLocked: priceLocked,
        transport: transport,
        pricingBasis: pricingBasis,
        quantityLocked: quantityLocked,
        submitLabel: submitLabel,
      ),
    );

class _ProposalSheet extends StatefulWidget {
  const _ProposalSheet({
    required this.title,
    required this.unit,
    required this.currency,
    required this.maxQuantity,
    this.initialQuantity,
    this.initialPrice,
    this.suggestedPriceLabel,
    required this.priceLocked,
    required this.transport,
    required this.pricingBasis,
    required this.quantityLocked,
    required this.submitLabel,
  });

  final String title;
  final String unit;
  final String currency;
  final double maxQuantity;
  final double? initialQuantity;
  final double? initialPrice;
  final String? suggestedPriceLabel;
  final bool priceLocked;
  final bool transport;
  final String pricingBasis;
  final bool quantityLocked;
  final String submitLabel;

  @override
  State<_ProposalSheet> createState() => _ProposalSheetState();
}

class _ProposalSheetState extends State<_ProposalSheet> {
  late final _qty = TextEditingController(text: formatQuantity(widget.initialQuantity ?? widget.maxQuantity));
  late final _price = TextEditingController(text: widget.initialPrice == null ? '' : widget.initialPrice!.toStringAsFixed(2));
  final _message = TextEditingController();
  late String _basis = widget.pricingBasis;
  String? _qtyError;
  String? _priceError;

  @override
  void dispose() {
    _qty.dispose();
    _price.dispose();
    _message.dispose();
    super.dispose();
  }

  double? _num(TextEditingController c) => double.tryParse(c.text.trim().replaceAll(',', '.'));

  double? get _total {
    final q = _num(_qty);
    final p = _num(_price);
    if (q == null || p == null) return null;
    return _basis == 'FLAT' ? p : q * p;
  }

  void _submit() {
    final q = _num(_qty);
    final p = _num(_price);
    setState(() {
      _qtyError = q == null || q <= 0
          ? 'Cantidad mayor que 0'
          : q > widget.maxQuantity + 1e-9
              ? 'Máximo ${formatQuantity(widget.maxQuantity, widget.unit)}'
              : null;
      _priceError = p == null || p <= 0 ? 'Precio mayor que 0' : null;
    });
    if (_qtyError != null || _priceError != null) return;
    Navigator.pop(
      context,
      ProposalInput(
        quantity: round3(q!),
        unitPrice: double.parse(p!.toStringAsFixed(4)),
        pricingBasis: widget.transport ? _basis : null,
        message: _message.text.trim().isEmpty ? null : _message.text.trim(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final u = unitLabel(widget.unit);
    final total = _total;
    return Padding(
      padding: EdgeInsets.fromLTRB(20, 0, 20, 20 + MediaQuery.of(context).viewInsets.bottom),
      child: SingleChildScrollView(
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, mainAxisSize: MainAxisSize.min, children: [
          Text(widget.title, style: AppTextStyles.headline),
          if (widget.suggestedPriceLabel != null) ...[
            const SizedBox(height: 6),
            Text(widget.suggestedPriceLabel!, style: AppTextStyles.muted),
          ],
          const SizedBox(height: 16),
          TextField(
            key: const Key('proposalQuantity'),
            controller: _qty,
            enabled: !widget.quantityLocked,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            onChanged: (_) => setState(() {}),
            decoration: InputDecoration(
              labelText: 'Cantidad ($u)',
              helperText: 'Disponible: ${formatQuantity(widget.maxQuantity, widget.unit)}',
              errorText: _qtyError,
            ),
          ),
          const SizedBox(height: 12),
          if (widget.transport) ...[
            SegmentedButton<String>(
              segments: const [
                ButtonSegment(value: 'FLAT', label: Text('Por viaje')),
                ButtonSegment(value: 'PER_UNIT', label: Text('Por unidad')),
              ],
              selected: {_basis},
              onSelectionChanged: widget.priceLocked ? null : (s) => setState(() => _basis = s.first),
            ),
            const SizedBox(height: 12),
          ],
          TextField(
            key: const Key('proposalPrice'),
            controller: _price,
            enabled: !widget.priceLocked,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            onChanged: (_) => setState(() {}),
            style: const TextStyle(fontSize: 22, fontWeight: FontWeight.w800),
            decoration: InputDecoration(
              labelText: widget.transport && _basis == 'FLAT' ? 'Tu precio por el viaje' : 'Tu precio por $u',
              prefixText: '${currencySymbol(widget.currency)} ',
              helperText: widget.priceLocked ? 'Precio fijo de la publicación: solo se negocia la cantidad' : null,
              errorText: _priceError,
            ),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _message,
            maxLength: 300,
            decoration: const InputDecoration(labelText: 'Mensaje (opcional)', hintText: 'Condiciones, fecha, forma de pago…'),
          ),
          Container(
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(color: AppColors.limeSoft, borderRadius: BorderRadius.circular(14)),
            child: Row(children: [
              const Text('Total', style: AppTextStyles.cardTitle),
              const Spacer(),
              Text(formatMoney(total, widget.currency), style: AppTextStyles.price.copyWith(fontSize: 22)),
            ]),
          ),
          const SizedBox(height: 6),
          const Text('Importe informativo: los pagos se realizan fuera de AgroRuta.', style: AppTextStyles.muted),
          const SizedBox(height: 16),
          PrimaryButton(key: const Key('proposalSubmit'), label: widget.submitLabel, icon: Icons.send, onPressed: _submit),
        ]),
      ),
    );
  }
}
