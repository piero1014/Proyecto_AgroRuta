/// Integración REAL (Sprint 6): registro por rol → necesidad → negociación con contraoferta → acuerdo →
/// solicitud de transporte → oferta del transportista → acuerdo logístico, con las clases de la app.
/// Ejecutar (PowerShell): $env:AGRORUTA_BACKEND_URL = "http://localhost:8081"; flutter test test/integration
/// No necesita cuenta de administrador: usa el auto-registro. Los datos quedan en la BD configurada.
library;

import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:agroruta_operacion/core/api/api_client.dart';
import 'package:agroruta_operacion/core/api/api_exception.dart';
import 'package:agroruta_operacion/core/util/catalog.dart';
import 'package:agroruta_operacion/features/auth/auth_api.dart';
import 'package:agroruta_operacion/features/market/market_api.dart';
import 'package:agroruta_operacion/features/market/market_models.dart';
import 'package:agroruta_operacion/features/profile/profile_models.dart';
import 'package:flutter_test/flutter_test.dart';

final String? backendUrl = Platform.environment['AGRORUTA_BACKEND_URL'];

class _User {
  _User(this.client, this.participantId);

  final ApiClient client;
  final String participantId;
  MarketApi get market => MarketApi(client);
  ProfileApi get profile => ProfileApi(client);
}

Future<_User> _register(AppRole role, String name, String email, ProfileFields fields) async {
  final r = await AuthApi(ApiClient(baseUrl: () => backendUrl!)).register(
    RegisterInput(role: role, displayName: name, email: email, password: 'Clave-Demo-2026', fields: fields).toJson(),
  );
  expect(r.user.role, 'OPERATOR');
  final client = ApiClient(baseUrl: () => backendUrl!, accessToken: () => r.accessToken);
  return _User(client, r.user.participantId!);
}

void main() {
  test('marketplace de punta a punta con cuentas auto-registradas', () async {
    final tag = Random.secure().nextInt(1 << 30).toRadixString(36);
    final today = DateTime.now().toUtc().subtract(const Duration(hours: 5)); // fecha de Lima

    // --- Registro por rol (POST /auth/register) ---
    final producer = await _register(
      AppRole.producer,
      'Fundo Lurín (demo S6 $tag)',
      'productor.$tag@demo.agroruta.pe',
      ProfileFields(
        documentType: 'DNI',
        documentNumber: '45678912',
        phone: '+51 987654321',
        locationDescription: 'Lurín, Lima',
        latitude: -12.27,
        longitude: -76.87,
        operationZone: 'Valle de Lurín',
        mainProducts: ['BANANA'],
      ),
    );
    final collector = await _register(
      AppRole.collector,
      'Acopio Chorrillos (demo S6 $tag)',
      'acopio.$tag@demo.agroruta.pe',
      ProfileFields(
        documentType: 'RUC',
        documentNumber: '20123456789',
        phone: '987111222',
        locationDescription: 'Chorrillos, Lima',
        businessType: 'Centro de acopio',
        mainProducts: ['BANANA', 'AVOCADO'],
      ),
    );
    final carrier = await _register(
      AppRole.carrier,
      'Transportes Callao (demo S6 $tag)',
      'transporte.$tag@demo.agroruta.pe',
      ProfileFields(
        documentType: 'RUC',
        documentNumber: '20987654321',
        phone: '987333444',
        locationDescription: 'Callao',
        operationZone: 'Lima – Callao',
        vehicleType: 'Camión pequeño',
        vehicleCapacity: 1000,
        vehicleCapacityUnit: 'KG',
      ),
    );

    // Correo repetido → 409 EMAIL_TAKEN
    await expectLater(
      _register(AppRole.producer, 'X', 'PRODUCTOR.$tag@demo.agroruta.pe',
          ProfileFields(documentType: 'DNI', documentNumber: '11111111', phone: '999999999', locationDescription: 'Lima', operationZone: 'Lima', mainProducts: ['MANGO'])),
      throwsA(isA<ApiException>().having((e) => e.code, 'code', 'EMAIL_TAKEN')),
    );
    // Login con el correo
    final login = await AuthApi(ApiClient(baseUrl: () => backendUrl!)).login('productor.$tag@demo.agroruta.pe', 'Clave-Demo-2026');
    expect(login.user.participantId, producer.participantId);

    // --- Perfil propio y privacidad ---
    final prof = await producer.profile.get();
    expect(prof.role, AppRole.producer);
    expect(prof.capabilities, containsAll(['PRODUCER', 'SELLER']));
    expect(prof.fields!.mainProducts, ['BANANA']);
    final updated = await producer.profile.update(
      displayName: 'Fundo Lurín SAC (demo S6 $tag)',
      fields: ProfileFields(
        documentType: 'DNI',
        documentNumber: '45678912',
        phone: '+51 987654321',
        locationDescription: 'Lurín, Lima',
        operationZone: 'Lurín y Pachacámac',
        mainProducts: ['BANANA', 'MANGO'],
      ),
    );
    expect(updated.fields!.operationZone, 'Lurín y Pachacámac');
    final publicView = jsonEncode(await collector.client.get('/participants/${producer.participantId}'));
    expect(publicView, isNot(contains('987654321')));
    expect(publicView, isNot(contains('45678912')));

    // --- El acopiador publica una necesidad; el productor la encuentra en su mercado ---
    final need = await collector.market.createPurchaseRequest({
      'buyerParticipantId': collector.participantId,
      'actingCapability': 'COLLECTOR',
      'productType': 'BANANA',
      'requestedQuantity': 80,
      'unit': 'KG',
      'qualityRequirements': 'PRIMERA',
      'deliveryLocation': {'description': 'Chorrillos, Lima'},
      'requiredAt': toIsoDate(today.add(const Duration(days: 3))),
      'targetPrice': 3.5,
      'currency': 'PEN',
      'terms': 'Transporte: se requiere (el comprador solicitará transporte).',
    });
    expect(need.status, 'ACTIVE');
    final market = await producer.market.searchProducts(listingType: ListingType.purchaseRequest, productType: 'BANANA', size: 100);
    expect(market.content.map((l) => l.id), contains(need.id));

    // --- Negociación: cotización → contraoferta → (turno) → aceptación ---
    var n = await producer.market.openProductNegotiation(need.id, {
      'participantId': producer.participantId,
      'actingCapability': 'PRODUCER',
      'quantity': 80,
      'unit': 'KG',
      'unitPrice': 3.6,
      'currency': 'PEN',
      'message': 'Cosecha de esta semana',
    });
    expect(n.effectiveStatus, 'PENDING');
    expect(n.isMyTurn(collector.participantId), isTrue);
    expect(n.isMyTurn(producer.participantId), isFalse);

    n = await collector.market.counteroffer(n.id, {'participantId': collector.participantId, 'unitPrice': 3.4, 'message': 'Puedo pagar 3.40'});
    expect(n.effectiveStatus, 'COUNTEROFFERED');
    expect(n.proposals.length, 2);
    expect(n.last!.totalAmount, closeTo(272, 0.001));

    await expectLater(
      collector.market.accept(n.id, collector.participantId),
      throwsA(isA<ApiException>().having((e) => e.code, 'code', 'NOT_YOUR_TURN')),
    );
    n = await producer.market.accept(n.id, producer.participantId);
    expect(n.effectiveStatus, 'ACCEPTED');
    expect(n.commercialAgreementId, isNotNull);

    // Un tercero no ve la negociación
    await expectLater(carrier.market.getNegotiation(n.id), throwsA(isA<ApiException>().having((e) => e.statusCode, 'status', 403)));

    final agreements = await collector.market.listCommercialAgreements(participantId: collector.participantId);
    final agreement = agreements.content.firstWhere((a) => a.id == n.commercialAgreementId);
    expect(agreement.quantity, 80);
    expect(agreement.unitPrice, closeTo(3.4, 1e-9));

    // --- Solicitud de transporte vinculada al acuerdo; el transportista oferta; se acepta ---
    final request = await collector.market.createTransportRequest({
      'requesterParticipantId': collector.participantId,
      'actingCapability': 'COLLECTOR',
      'cargoDescription': 'Banano 80 kg (demo S6 $tag)',
      'productType': 'BANANA',
      'quantity': 80,
      'unit': 'KG',
      'pickupLocation': {'description': 'Lurín, Lima'},
      'deliveryLocation': {'description': 'Chorrillos, Lima'},
      'requiredDate': toIsoDate(today.add(const Duration(days: 3))),
      'refrigerationRequired': false,
      'targetPrice': 85,
      'pricingBasis': 'FLAT',
      'currency': 'PEN',
      'relatedCommercialAgreementId': agreement.id,
    });
    final loads = await carrier.market.searchTransport(listingType: ListingType.transportRequest, size: 100);
    expect(loads.content.map((l) => l.id), contains(request.id));
    expect(loads.content.firstWhere((l) => l.id == request.id).price, 85);

    var t = await carrier.market.openTransportNegotiation(request.id, {
      'participantId': carrier.participantId,
      'actingCapability': 'CARRIER',
      'quantity': 80,
      'unit': 'KG',
      'unitPrice': 95,
      'pricingBasis': 'FLAT',
      'currency': 'PEN',
      'message': 'Camión pequeño, salida 08:00',
    });
    expect(t.market, 'TRANSPORT');
    expect(t.last!.totalAmount, 95);
    t = await collector.market.accept(t.id, collector.participantId);
    expect(t.effectiveStatus, 'ACCEPTED');
    expect(t.logisticsAgreementId, isNotNull);

    final listingAfter = await collector.market.getTransportRequest(request.id);
    expect(listingAfter.status, 'FULLY_COMMITTED');
  }, skip: backendUrl == null ? 'Defina AGRORUTA_BACKEND_URL para ejecutar contra el backend real' : false);
}
