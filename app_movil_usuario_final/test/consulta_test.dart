import 'dart:convert';
import 'dart:io';

import 'package:agroruta_consulta/core/public_api.dart';
import 'package:agroruta_consulta/core/public_traceability.dart';
import 'package:agroruta_consulta/main.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

const token = 'rOKpRK7pFCHj9wXhbycP5ONSVVAPv5_goDkTR5asb8U';

final publicBody = {
  'lotCode': 'LOT-2026-000066',
  'product': {'type': 'AVOCADO', 'variety': 'HASS'},
  'origin': {'publicProducerName': 'Productores Huaral', 'locationDescription': 'Huaral, Lima, Peru'},
  'productionDate': null,
  'harvestDate': '2026-11-07',
  'quantity': {'value': 600, 'unit': 'KG'},
  'events': [
    {'type': 'LOT_REGISTERED', 'occurredAt': '2026-11-07T15:00:00Z', 'locationDescription': 'Huaral', 'description': 'Lote registrado', 'lotCode': 'LOT-2026-000065'},
    {
      'type': 'MOVED',
      'occurredAt': '2026-11-09T07:33:18Z',
      'locationDescription': null,
      'description': 'Traslado',
      'lotCode': 'LOT-2026-000066',
      'fromLocationDescription': 'Huaral, Lima',
      'toLocationDescription': 'Mercado Mayorista de Lima',
    },
  ],
  'genealogy': {'isSubLot': true, 'originalLotCode': 'LOT-2026-000065', 'parentLotCode': 'LOT-2026-000065', 'lineage': ['LOT-2026-000065'], 'subLotCount': 0},
  'lastUpdatedAt': '2026-11-09T07:33:18Z',
  'campoFuturo': 'ignorado',
};

PublicTraceabilityApi apiWith(MockClient client) => PublicTraceabilityApi(client: client, baseUrl: () => 'http://backend.test');

MockClient okClient(List<Uri> calls) => MockClient((req) async {
      calls.add(req.url);
      return http.Response(jsonEncode(publicBody), 200, headers: {'content-type': 'application/json; charset=utf-8'});
    });

http.Response notFoundResponse() =>
    http.Response(jsonEncode({'status': 404, 'code': 'PUBLIC_TRACEABILITY_NOT_FOUND', 'message': 'x', 'details': []}), 404);

void main() {
  group('extractPublicToken (contrato 2.1)', () {
    test('acepta la URL del QR o el token y rechaza lo inválido', () {
      expect(extractPublicToken('http://localhost:5173/lote/$token'), token);
      expect(extractPublicToken('https://agroruta.pe/lote/$token/'), token);
      expect(extractPublicToken('  $token '), token);
      expect(extractPublicToken('http://x/lote/corto'), isNull);
      expect(extractPublicToken('hola mundo'), isNull);
      expect(extractPublicToken(''), isNull);
    });
  });

  group('PublicTraceabilityApi', () {
    test('consulta solo el endpoint público y convierte el contrato 3', () async {
      final calls = <Uri>[];
      final data = await apiWith(okClient(calls)).fetch(token);
      expect(calls.single.toString(), 'http://backend.test/api/v1/public/traceability/$token');
      expect(data.lotCode, 'LOT-2026-000066');
      expect(data.genealogy!.isSubLot, isTrue);
      expect(data.events.last.toLocationDescription, 'Mercado Mayorista de Lima');
      expect(formatQuantity(data.quantity, data.unit), '600 kg');
    });

    test('404 -> NotFoundFailure; 500 -> ServerFailure; sin red -> NetworkFailure', () async {
      await expectLater(apiWith(MockClient((_) async => notFoundResponse())).fetch(token), throwsA(isA<NotFoundFailure>()));
      final server = apiWith(MockClient((_) async => http.Response(jsonEncode({'status': 500, 'code': 'INTERNAL_ERROR', 'message': 'x'}), 500)));
      await expectLater(server.fetch(token), throwsA(isA<ServerFailure>().having((e) => e.code, 'code', 'INTERNAL_ERROR')));
      final offline = apiWith(MockClient((_) async => throw const SocketException('Network is unreachable')));
      await expectLater(offline.fetch(token), throwsA(isA<NetworkFailure>()));
    });
  });

  test('fechas en hora de Perú y etiquetas', () {
    expect(formatInstant(DateTime.utc(2026, 11, 9, 7, 33)), '09/11/2026 02:33');
    expect(formatDate('2026-11-07'), '07/11/2026');
    expect(productLabel('AVOCADO'), 'Palta');
    expect(productLabel('NUEVO_CODIGO'), 'NUEVO_CODIGO');
  });

  group('Pantallas', () {
    testWidgets('un código inválido muestra el error y no consulta al backend', (tester) async {
      final calls = <Uri>[];
      await tester.pumpWidget(ConsultaApp(api: apiWith(okClient(calls))));
      await tester.enterText(find.byKey(const Key('codeField')), 'no-es-un-qr');
      await tester.tap(find.byKey(const Key('lookupButton')));
      await tester.pump();
      expect(find.textContaining('El código no es válido'), findsOneWidget);
      expect(calls, isEmpty);
    });

    testWidgets('URL válida -> ficha con producto, origen, procedencia e historia', (tester) async {
      final calls = <Uri>[];
      await tester.pumpWidget(ConsultaApp(api: apiWith(okClient(calls))));
      await tester.enterText(find.byKey(const Key('codeField')), 'http://localhost:5173/lote/$token');
      await tester.tap(find.byKey(const Key('lookupButton')));
      await tester.pumpAndSettle();
      expect(find.text('Palta · HASS'), findsOneWidget);
      expect(find.text('Lote LOT-2026-000066'), findsOneWidget);
      expect(find.text('Productores Huaral'), findsOneWidget);
      expect(find.textContaining('Parte del lote original LOT-2026-000065'), findsOneWidget);
      await tester.scrollUntilVisible(find.textContaining('no es la temperatura del producto'), 200);
      expect(find.textContaining('Huaral, Lima → Mercado Mayorista de Lima'), findsOneWidget);
    });

    testWidgets('QR revocado o inexistente: mensaje claro, sin reintento', (tester) async {
      await tester.pumpWidget(ConsultaApp(api: apiWith(MockClient((_) async => notFoundResponse()))));
      await tester.enterText(find.byKey(const Key('codeField')), token);
      await tester.tap(find.byKey(const Key('lookupButton')));
      await tester.pumpAndSettle();
      expect(find.text('Código no encontrado'), findsOneWidget);
      expect(find.text('Reintentar'), findsNothing);
    });
  });
}
