/// Utilidades de conversión JSON <-> Dart sin dependencias externas.
library;

import 'dart:math';

DateTime? parseInstant(Object? v) => v == null ? null : DateTime.parse(v as String).toUtc();

double? parseNum(Object? v) => v == null ? null : (v as num).toDouble();

double parseNumReq(Object? v) => (v as num).toDouble();

/// ISO-8601 en UTC con `Z` (el contrato exige zona u offset).
String toIsoUtc(DateTime t) => t.toUtc().toIso8601String();

List<T> parseList<T>(Object? v, T Function(Map<String, dynamic>) f) =>
    v is List ? v.whereType<Map<String, dynamic>>().map(f).toList() : <T>[];

/// Redondea a 3 decimales (precisión de cantidades del backend: 11 enteros, 3 decimales).
double round3(double v) => (v * 1000).roundToDouble() / 1000;

final Random _rnd = Random.secure();

/// UUID v4 aleatorio (RFC 4122), usado para `clientPointId` y `clientObservationId`.
String uuidV4() {
  final b = List<int>.generate(16, (_) => _rnd.nextInt(256));
  b[6] = (b[6] & 0x0f) | 0x40;
  b[8] = (b[8] & 0x3f) | 0x80;
  String h(int i) => b[i].toRadixString(16).padLeft(2, '0');
  final s = List.generate(16, h).join();
  return '${s.substring(0, 8)}-${s.substring(8, 12)}-${s.substring(12, 16)}-${s.substring(16, 20)}-${s.substring(20)}';
}

final RegExp uuidPattern = RegExp(r'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$');
