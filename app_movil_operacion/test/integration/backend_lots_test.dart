/// Integración REAL: registro de lote desde la app operativa (primera entrega del prompt).
/// Ejecutar (PowerShell): $env:AGRORUTA_BACKEND_URL = "http://localhost:8081"; flutter test test/integration
library;

import 'dart:convert';
import 'dart:io';

import 'package:agroruta_operacion/core/api/api_client.dart';
import 'package:agroruta_operacion/core/api/api_exception.dart';
import 'package:agroruta_operacion/features/lots/lot_models.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;

import '../support/auth_harness.dart';

final String? backendUrl = Platform.environment['AGRORUTA_BACKEND_URL'];

void main() {
  test('registrar lote → código legible + URL pública → la ficha pública responde', () async {
    // Sprint 5: registrar lotes exige una cuenta OPERATOR con capacidad de productor/acopio.
    final auth = await AuthHarness.connect(backendUrl!);
    final client = ApiClient(baseUrl: () => backendUrl!, httpClient: auth);
    final producer = await client.post('/participants', {
      'displayName': 'Cacaoteros Tingo María (demo app operación)',
      'participantType': 'PRODUCER',
    }) as Map<String, dynamic>;
    final api = LotApi(client);
    final now = DateTime.now().toUtc().subtract(const Duration(hours: 5)); // fecha de Lima
    final lot = await api.create(CreateLotInput(
      productType: 'CACAO',
      variety: 'CCN51',
      quantity: 350.5,
      unit: 'KG',
      locationDescription: 'Tingo María, Huánuco, Peru',
      latitude: -9.29,
      longitude: -75.99,
      producerName: 'Cacaoteros Tingo María (demo app operación)',
      harvestDate: DateTime(now.year, now.month, now.day),
    ));
    expect(lot.code, matches(RegExp(r'^[A-Z]+-\d{4}-\d{6}$')));
    expect(lot.quantity, 350.5);
    expect(producer['id'], isNotNull);
    expect(lot.publicTraceabilityUrl, isNotNull);
    expect((await api.get(lot.id)).code, lot.code);
    expect((await api.list(size: 50)).content.map((l) => l.id), contains(lot.id));

    // Ficha pública por el token de la URL del QR: sin id interno ni coordenadas.
    final token = Uri.parse(lot.publicTraceabilityUrl!).pathSegments.last;
    final pub = await http.get(Uri.parse('$backendUrl/api/v1/public/traceability/$token'));
    expect(pub.statusCode, 200);
    final body = utf8.decode(pub.bodyBytes);
    expect((jsonDecode(body) as Map)['lotCode'], lot.code);
    expect(body, isNot(contains(lot.id)));
    expect(body, isNot(contains('-75.99')));

    // El backend sigue siendo quien valida: una fecha futura enviada sin pasar por validate() se rechaza.
    final future = CreateLotInput(
        productType: 'CACAO', quantity: 1, unit: 'KG', locationDescription: 'x', producerName: 'p',
        harvestDate: DateTime(now.year + 1, 1, 1));
    Object? err;
    try {
      await api.create(future);
    } catch (e) {
      err = e;
    }
    expect(err, isA<ApiException>());
    expect((err as ApiException).code, 'VALIDATION_ERROR');
  }, skip: backendUrl == null ? 'Definir AGRORUTA_BACKEND_URL para ejecutar contra el backend real' : false);
}
