/// Integración REAL con el backend: crea un lote (preparación; no es parte de esta app) y lo consulta
/// por el token de su URL pública, igual que al escanear el QR.
/// Ejecutar (PowerShell): $env:AGRORUTA_BACKEND_URL="http://localhost:8081"; flutter test test/integration
/// (Sprint 5) además AGRORUTA_ADMIN_USER y AGRORUTA_ADMIN_PASSWORD para preparar el lote con una cuenta productora.
library;

import 'dart:convert';
import 'dart:io';

import 'package:agroruta_consulta/core/public_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

final String? backendUrl = Platform.environment['AGRORUTA_BACKEND_URL'];

void main() {
  test('QR -> token -> ficha pública del backend real', () async {
    final today = DateTime.now().toUtc().subtract(const Duration(hours: 5)).toIso8601String().substring(0, 10);
    // Preparación (Sprint 5): el lote lo registra una cuenta OPERATOR productora; la consulta pública no usa token.
    final producerToken = await _producerToken(backendUrl!);
    final res = await http.post(
      Uri.parse('$backendUrl/api/v1/lots'),
      headers: {'Content-Type': 'application/json', 'Authorization': 'Bearer $producerToken'},
      body: jsonEncode({
        'productType': 'COFFEE',
        'variety': 'TYPICA',
        'quantity': 25,
        'unit': 'BOX',
        'productionLocation': {'description': 'Villa Rica, Pasco, Peru', 'latitude': -10.73, 'longitude': -75.27},
        'producerName': 'Cafetaleros Villa Rica (demo app consulta)',
        'harvestDate': today,
      }),
    );
    expect(res.statusCode, 201);
    final lot = jsonDecode(utf8.decode(res.bodyBytes)) as Map<String, dynamic>;
    final token = extractPublicToken(lot['publicTraceabilityUrl'] as String)!;

    final api = PublicTraceabilityApi(baseUrl: () => backendUrl!);
    final data = await api.fetch(token);
    expect(data.lotCode, lot['code']);
    expect(data.productType, 'COFFEE');
    expect(data.producerName, 'Cafetaleros Villa Rica (demo app consulta)');
    expect(data.events.map((e) => e.type), contains('LOT_REGISTERED'));

    final raw = (await http.get(Uri.parse('$backendUrl/api/v1/public/traceability/$token'))).body;
    expect(raw, isNot(contains(lot['id'] as String)), reason: 'nunca el id interno');
    expect(raw, isNot(contains('-10.73')), reason: 'nunca coordenadas');

    await expectLater(api.fetch('A' * 43), throwsA(isA<NotFoundFailure>()));
  }, skip: backendUrl == null ? 'Definir AGRORUTA_BACKEND_URL para ejecutar contra el backend real' : false);
}

/// Admin (AGRORUTA_ADMIN_USER/PASSWORD) crea un productor y su cuenta OPERATOR; devuelve su token.
Future<String> _producerToken(String base) async {
  Future<Map<String, dynamic>> post(String path, Object body, [String? token]) async {
    final r = await http.post(Uri.parse('$base/api/v1$path'),
        headers: {'Content-Type': 'application/json', if (token != null) 'Authorization': 'Bearer $token'}, body: jsonEncode(body));
    if (r.statusCode >= 300) throw StateError('$path ${r.statusCode} ${r.body}');
    return jsonDecode(utf8.decode(r.bodyBytes)) as Map<String, dynamic>;
  }

  final env = Platform.environment;
  final admin = (await post('/auth/login', {'username': env['AGRORUTA_ADMIN_USER'], 'password': env['AGRORUTA_ADMIN_PASSWORD']}))['accessToken'] as String;
  final producer = await post('/participants', {'displayName': 'Cafetaleros Villa Rica (demo app consulta)', 'participantType': 'PRODUCER'}, admin);
  final username = 'consulta-${DateTime.now().microsecondsSinceEpoch}';
  const password = 'Prueba-Integracion-1';
  await post('/users', {'username': username, 'password': password, 'role': 'OPERATOR', 'participantId': producer['id']}, admin);
  return (await post('/auth/login', {'username': username, 'password': password}))['accessToken'] as String;
}
