/// Catálogo de presentación de productos. El backend solo exige un código en MAYÚSCULAS
/// (`^[A-Z][A-Z0-9_]*$`); estas etiquetas y emojis son de la app y no son datos del servidor.
library;

class ProductInfo {
  const ProductInfo(this.code, this.label, this.emoji);

  final String code;
  final String label;
  final String emoji;
}

const productCatalog = <ProductInfo>[
  ProductInfo('BANANA', 'Banano', '🍌'),
  ProductInfo('AVOCADO', 'Palta', '🥑'),
  ProductInfo('POTATO', 'Papa', '🥔'),
  ProductInfo('MANGO', 'Mango', '🥭'),
  ProductInfo('TOMATO', 'Tomate', '🍅'),
  ProductInfo('ONION', 'Cebolla', '🧅'),
  ProductInfo('CORN', 'Maíz', '🌽'),
  ProductInfo('LEMON', 'Limón', '🍋'),
  ProductInfo('ORANGE', 'Naranja', '🍊'),
  ProductInfo('GRAPE', 'Uva', '🍇'),
  ProductInfo('APPLE', 'Manzana', '🍎'),
  ProductInfo('CARROT', 'Zanahoria', '🥕'),
  ProductInfo('RICE', 'Arroz', '🌾'),
  ProductInfo('QUINOA', 'Quinua', '🌾'),
  ProductInfo('COFFEE', 'Café', '☕'),
  ProductInfo('CACAO', 'Cacao', '🍫'),
  ProductInfo('BLUEBERRY', 'Arándano', '🫐'),
  ProductInfo('CATTLE', 'Ganado vacuno', '🐄'),
  ProductInfo('MILK', 'Leche', '🥛'),
];

ProductInfo productInfo(String? code) {
  if (code == null) return const ProductInfo('', 'Producto', '📦');
  for (final p in productCatalog) {
    if (p.code == code) return p;
  }
  final pretty = code.replaceAll('_', ' ').toLowerCase();
  return ProductInfo(code, pretty.isEmpty ? code : pretty[0].toUpperCase() + pretty.substring(1), '📦');
}

/// Convierte un nombre libre ("palta hass") en un código válido para el backend ("PALTA_HASS").
String toProductCode(String text) {
  const accents = {'Á': 'A', 'É': 'E', 'Í': 'I', 'Ó': 'O', 'Ú': 'U', 'Ü': 'U', 'Ñ': 'N'};
  var s = text.trim().toUpperCase();
  accents.forEach((k, v) => s = s.replaceAll(k, v));
  s = s.replaceAll(RegExp(r'[^A-Z0-9]+'), '_').replaceAll(RegExp(r'^_+|_+$'), '');
  if (s.isNotEmpty && !RegExp(r'^[A-Z]').hasMatch(s)) s = 'P_$s';
  return s.length > 50 ? s.substring(0, 50) : s;
}

/// Calidades sugeridas (el backend acepta texto libre de hasta 100 caracteres).
const qualityOptions = ['EXTRA', 'PRIMERA', 'SEGUNDA', 'TERCERA'];

String qualityLabel(String? q) => switch (q) {
      'EXTRA' => 'Extra',
      'PRIMERA' => 'Primera',
      'SEGUNDA' => 'Segunda',
      'TERCERA' => 'Tercera',
      null || '' => 'Sin especificar',
      _ => q,
    };

String currencySymbol(String? c) => switch (c) {
      'USD' => 'US\$',
      _ => 'S/',
    };

String _money(double v) => v.toStringAsFixed(2);

/// "S/ 3.50/kg" — precio por unidad de la publicación.
String formatUnitPrice(double? price, String? currency, String unit) {
  if (price == null) return 'Precio a convenir';
  final u = switch (unit) { 'KG' => 'kg', 'T' => 't', 'BOX' => 'caja', 'UNIT' => 'unid.', _ => unit };
  return '${currencySymbol(currency)} ${_money(price)}/$u';
}

String formatMoney(double? amount, String? currency) =>
    amount == null ? '—' : '${currencySymbol(currency)} ${_money(amount)}';

const _months = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'set', 'oct', 'nov', 'dic'];

/// "28 nov" (fecha de calendario, sin hora).
String formatShortDate(DateTime? d) => d == null ? '—' : '${d.day} ${_months[d.month - 1]}';

/// "hace 5 min", "09:30", "28 nov".
String formatRelative(DateTime? t) {
  if (t == null) return '';
  final l = t.toLocal();
  final diff = DateTime.now().difference(l);
  if (diff.inMinutes < 1) return 'ahora';
  if (diff.inMinutes < 60) return 'hace ${diff.inMinutes} min';
  if (diff.inHours < 24) return '${l.hour.toString().padLeft(2, '0')}:${l.minute.toString().padLeft(2, '0')}';
  return formatShortDate(l);
}

/// Fecha `YYYY-MM-DD` del contrato.
String toIsoDate(DateTime d) =>
    '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

DateTime? parseIsoDate(Object? v) => v == null ? null : DateTime.tryParse(v as String);
