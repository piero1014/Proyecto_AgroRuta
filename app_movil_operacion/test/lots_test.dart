import 'dart:convert';

import 'package:agroruta_operacion/core/api/api_client.dart';
import 'package:agroruta_operacion/core/api/api_exception.dart';
import 'package:agroruta_operacion/features/lots/lot_models.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

CreateLotInput input({
  String productType = 'AVOCADO',
  String? variety = 'HASS',
  double? quantity = 1000,
  String unit = 'KG',
  String location = 'Huaral, Lima, Peru',
  double? lat,
  double? lon,
  String producer = 'Productores Huaral',
  DateTime? production,
  DateTime? harvest,
}) =>
    CreateLotInput(
      productType: productType,
      variety: variety,
      quantity: quantity,
      unit: unit,
      locationDescription: location,
      latitude: lat,
      longitude: lon,
      producerName: producer,
      productionDate: production,
      harvestDate: harvest ?? DateTime(2026, 11, 2),
    );

final today = DateTime(2026, 11, 9);

void main() {
  test('CreateLotRequest válido: JSON con los nombres del contrato §2.1 y fechas YYYY-MM-DD', () {
    final i = input(lat: -11.495, lon: -77.207, production: DateTime(2026, 11, 1));
    expect(i.validate(today: today), isEmpty);
    expect(i.toJson(), {
      'productType': 'AVOCADO',
      'variety': 'HASS',
      'quantity': 1000.0,
      'unit': 'KG',
      'productionLocation': {'description': 'Huaral, Lima, Peru', 'latitude': -11.495, 'longitude': -77.207},
      'producerName': 'Productores Huaral',
      'productionDate': '2026-11-01',
      'harvestDate': '2026-11-02',
    });
    // Sin variedad ni coordenadas: no se envían.
    final minimal = input(variety: null).toJson();
    expect(minimal.containsKey('variety'), isFalse);
    expect((minimal['productionLocation'] as Map).keys, ['description']);
  });

  test('reglas del contrato replicadas antes de enviar', () {
    Map<String, String> v(CreateLotInput i) => i.validate(today: today);
    expect(v(input(productType: 'palta')), contains('productType'));
    expect(v(input(productType: '')), contains('productType'));
    expect(v(input(variety: 'hass')), contains('variety'));
    expect(v(input(quantity: 0)), contains('quantity'));
    expect(v(input(quantity: null)), contains('quantity'));
    expect(v(input(quantity: 1.2345)), contains('quantity'));
    expect(v(input(unit: 'LB')), contains('unit'));
    expect(v(input(location: '  ')), contains('productionLocation.description'));
    expect(v(input(lat: -11.4)), contains('productionLocation.latitude'), reason: 'latitud sin longitud');
    expect(v(input(lat: -95, lon: -77)), contains('productionLocation.latitude'));
    expect(v(input(producer: 'x' * 151)), contains('producerName'));
    expect(v(CreateLotInput(productType: 'AVOCADO', quantity: 1, unit: 'KG', locationDescription: 'x', producerName: 'p')), contains('harvestDate'));
    expect(v(input(harvest: DateTime(2026, 11, 10))), contains('harvestDate'), reason: 'fecha futura');
    expect(v(input(harvest: DateTime(2026, 11, 9))), isEmpty, reason: 'hoy es válido');
  });

  test('LotApi: 201 → Lot con código y URL del QR; 400 → ApiException con detalles por campo', () async {
    final calls = <http.Request>[];
    final client = MockClient((req) async {
      calls.add(req);
      final body = jsonDecode(req.body) as Map<String, dynamic>;
      if (body['producerName'] == 'rechazar') {
        return http.Response(
            jsonEncode({'status': 400, 'code': 'VALIDATION_ERROR', 'message': 'La solicitud contiene datos invalidos',
              'details': [{'field': 'harvestDate', 'message': 'no puede ser futura'}]}),
            400);
      }
      return http.Response(
          jsonEncode({
            'id': '7b1d1c3e-0000-4000-8000-000000000001', 'code': 'LOT-2026-000001', 'productType': 'AVOCADO', 'variety': 'HASS',
            'quantity': 1000, 'unit': 'KG', 'productionLocation': {'description': 'Huaral, Lima, Peru', 'latitude': null, 'longitude': null},
            'producerName': 'Productores Huaral', 'productionDate': null, 'harvestDate': '2026-11-02',
            'createdAt': '2026-11-09T08:00:00.123Z', 'parentLotId': null, 'traceabilityStatus': 'ACTIVE',
            'publicTraceabilityUrl': 'http://localhost:5173/lote/rOKpRK7pFCHj9wXhbycP5ONSVVAPv5_goDkTR5asb8U',
            'availableQuantity': 1000, 'rootLotId': '7b1d1c3e-0000-4000-8000-000000000001',
          }),
          201);
    });
    final api = LotApi(ApiClient(httpClient: client, baseUrl: () => 'http://backend.test'));
    final lot = await api.create(input());
    expect(calls.single.method, 'POST');
    expect(calls.single.url.toString(), 'http://backend.test/api/v1/lots');
    expect(lot.code, 'LOT-2026-000001');
    expect(lot.publicTraceabilityUrl, endsWith('/lote/rOKpRK7pFCHj9wXhbycP5ONSVVAPv5_goDkTR5asb8U'));
    expect(lot.locationDescription, 'Huaral, Lima, Peru');

    Object? err;
    try {
      await api.create(input(producer: 'rechazar'));
    } catch (e) {
      err = e;
    }
    expect(err, isA<ApiException>());
    final apiErr = err as ApiException;
    expect(apiErr.code, 'VALIDATION_ERROR');
    expect(apiErr.details.single.field, 'harvestDate');
  });
}
