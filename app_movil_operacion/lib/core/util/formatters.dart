/// Formato de presentación (hora local del dispositivo; la API trabaja en UTC).
library;

String _two(int v) => v.toString().padLeft(2, '0');

String formatDateTime(DateTime? t) {
  if (t == null) return '—';
  final l = t.toLocal();
  return '${_two(l.day)}/${_two(l.month)}/${l.year} ${_two(l.hour)}:${_two(l.minute)}:${_two(l.second)}';
}

String formatQuantity(double? q, [String? unit]) {
  if (q == null) return '—';
  final s = q == q.roundToDouble() ? q.toStringAsFixed(0) : q.toStringAsFixed(3).replaceFirst(RegExp(r'0+$'), '');
  return unit == null ? s : '$s ${unitLabel(unit)}';
}

String unitLabel(String unit) => switch (unit) {
      'KG' => 'kg',
      'T' => 't',
      'BOX' => 'cajas',
      'UNIT' => 'unid.',
      _ => unit,
    };

String shortId(String? id) => id == null ? '—' : (id.length > 8 ? id.substring(0, 8) : id);
