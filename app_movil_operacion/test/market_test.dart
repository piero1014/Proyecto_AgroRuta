import 'package:agroruta_operacion/core/util/catalog.dart';
import 'package:agroruta_operacion/features/market/market_models.dart';
import 'package:agroruta_operacion/features/profile/profile_models.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('Perfil y registro (ADR-044)', () {
    ProfileFields base({String doc = 'DNI', String num = '45678912', List<String> products = const ['BANANA']}) => ProfileFields(
          documentType: doc,
          documentNumber: num,
          phone: '+51 987654321',
          locationDescription: 'Lurín',
          operationZone: 'Valle de Lurín',
          mainProducts: products,
        );

    test('reglas por rol iguales al backend', () {
      expect(base().validate(AppRole.producer), isEmpty);
      expect(base(products: []).validate(AppRole.producer).keys, contains('mainProducts'));
      expect(base(num: '1234567').validate(AppRole.producer).keys, contains('documentNumber'));
      expect(base(doc: 'RUC', num: '20123456789').validate(AppRole.producer), isEmpty);
      final carrier = base().validate(AppRole.carrier);
      expect(carrier.keys, containsAll(['vehicleType', 'vehicleCapacity']));
      expect(base().validate(AppRole.collector).keys, contains('businessType'));
    });

    test('cuerpo de POST /auth/register usa los nombres del contrato', () {
      final body = RegisterInput(
        role: AppRole.carrier,
        displayName: ' Transportes Callao ',
        email: 'T@x.pe ',
        password: 'Clave-Segura-1',
        fields: ProfileFields(
          documentType: 'RUC',
          documentNumber: '20123456789',
          phone: '987654321',
          locationDescription: 'Callao',
          operationZone: 'Lima',
          vehicleType: 'Camión pequeño',
          vehicleCapacity: 1000,
          vehicleCapacityUnit: 'KG',
        ),
      ).toJson();
      expect(body['role'], 'CARRIER');
      expect(body['displayName'], 'Transportes Callao');
      final profile = body['profile'] as Map<String, dynamic>;
      expect(profile['location'], {'description': 'Callao', 'latitude': null, 'longitude': null});
      expect(profile['vehicleCapacityUnit'], 'KG');
      expect(profile['businessType'], isNull);
    });

    test('rol inferido para cuentas sin perfil', () {
      expect(AppRole.fromParticipantType('INTERMEDIARY'), AppRole.collector);
      expect(AppRole.fromParticipantType('CARRIER'), AppRole.carrier);
      expect(AppRole.fromCode('COLLECTOR'), AppRole.collector);
    });
  });

  group('Marketplace', () {
    test('ProductListingSummary y precio por unidad', () {
      final l = ProductListing.fromSummary({
        'id': 'a',
        'listingType': 'PURCHASE_REQUEST',
        'participantId': 'p',
        'actingCapability': 'COLLECTOR',
        'productType': 'BANANA',
        'quantity': 80,
        'availableQuantity': 80,
        'unit': 'KG',
        'locationDescription': 'Chorrillos',
        'requiredAt': '2026-11-28',
        'price': 3.5,
        'currency': 'PEN',
        'lotCount': 0,
        'status': 'ACTIVE',
      });
      expect(l.isOffer, isFalse);
      expect(l.product.emoji, '🍌');
      expect(formatUnitPrice(l.price, l.currency, l.unit), 'S/ 3.50/kg');
      expect(formatShortDate(l.date), '28 nov');
      expect(listingStatusView(l.status).$1, 'Publicado');
    });

    test('turnos de la negociación según awaitingResponseFrom', () {
      final n = Negotiation.fromJson({
        'id': 'n',
        'market': 'PRODUCT',
        'listingId': 'l',
        'requester': {'participantId': 'prod', 'capability': 'PRODUCER'},
        'recipient': {'participantId': 'acop', 'capability': 'COLLECTOR'},
        'status': 'COUNTEROFFERED',
        'effectiveStatus': 'COUNTEROFFERED',
        'awaitingResponseFrom': 'prod',
        'proposals': [
          {'id': '2', 'sequenceNumber': 2, 'proposedByParticipantId': 'acop', 'quantity': 80, 'unit': 'KG', 'unitPrice': 3.4, 'currency': 'PEN', 'totalAmount': 272},
          {'id': '1', 'sequenceNumber': 1, 'proposedByParticipantId': 'prod', 'quantity': 80, 'unit': 'KG', 'unitPrice': 3.6, 'currency': 'PEN', 'totalAmount': 288},
        ],
      });
      expect(n.proposals.first.sequenceNumber, 1, reason: 'se ordenan por secuencia');
      expect(n.last!.unitPrice, 3.4);
      expect(n.isMyTurn('prod'), isTrue);
      expect(n.isMyTurn('acop'), isFalse);
      expect(n.counterpartOf('acop'), 'prod');
      final expired = Negotiation.fromJson({
        'id': 'n',
        'market': 'PRODUCT',
        'listingId': 'l',
        'requester': {'participantId': 'prod'},
        'recipient': {'participantId': 'acop'},
        'status': 'PENDING',
        'effectiveStatus': 'EXPIRED',
        'awaitingResponseFrom': 'acop',
        'proposals': [],
      });
      expect(expired.isMyTurn('acop'), isFalse, reason: 'una negociación vencida no espera respuesta');
    });

    test('código de producto válido para el backend', () {
      expect(toProductCode('palta hass'), 'PALTA_HASS');
      expect(toProductCode('Ñame'), 'NAME');
      expect(toProductCode('5 frutas'), 'P_5_FRUTAS');
      expect(RegExp(r'^[A-Z][A-Z0-9_]*$').hasMatch(toProductCode('café orgánico')), isTrue);
    });
  });
}
