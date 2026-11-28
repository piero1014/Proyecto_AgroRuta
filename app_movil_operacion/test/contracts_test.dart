import 'package:agroruta_operacion/core/api/api_exception.dart';
import 'package:agroruta_operacion/features/environment/environment_models.dart';
import 'package:agroruta_operacion/features/transport/transport_models.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('TransportOperationResponse del contrato §6.1 se interpreta completo', () {
    final op = TransportOperation.fromJson({
      'id': 'op', 'logisticsAgreementId': 'la', 'relatedCommercialAgreementId': 'ca',
      'carrierParticipantId': 'c', 'shipperParticipantId': 's',
      'status': 'IN_TRANSIT', 'allowedActions': ['REPORT_TRACKING', 'REPORT_OBSERVATION', 'ARRIVE'],
      'cargoDescription': 'Palta Hass 900 kg', 'quantity': 900, 'unit': 'KG',
      'origin': 'Huaral, Lima', 'destination': 'Mercado Mayorista de Lima',
      'plannedPickupAt': null, 'plannedDeliveryAt': null, 'trackingIntervalMinutes': 15,
      'vehicle': {'plate': 'ABC-123', 'vehicleType': 'REFRIGERATED_TRUCK', 'description': 'Furgón'},
      'driverName': 'x',
      'lots': [
        {'lotId': 'l1', 'lotCode': 'LOT-2026-000020', 'parentLotId': 'p', 'rootLotId': 'r', 'rootLotCode': 'LOT-2026-000019', 'subLot': true, 'quantity': 600, 'unit': 'KG'},
        {'lotId': 'l2', 'lotCode': 'LOT-2026-000022', 'parentLotId': null, 'rootLotId': 'l2', 'rootLotCode': 'LOT-2026-000022', 'subLot': false, 'quantity': 300.5, 'unit': 'KG'},
      ],
      'assignedAt': '2026-11-07T10:00:00Z', 'readyAt': '2026-11-07T10:05:00Z', 'startedAt': '2026-11-07T10:10:00.123456Z',
      'arrivedAt': null, 'deliveredAt': null, 'completedAt': null, 'cancelledAt': null, 'cancelReason': null,
      'createdAt': '2026-11-07T09:00:00Z', 'updatedAt': '2026-11-07T10:10:00Z',
    });
    expect(op.allows(TransportAction.arrive), isTrue);
    expect(op.allows(TransportAction.start), isFalse);
    expect(op.cargoTotal, 900.5);
    expect(op.lots.first.subLot, isTrue);
    expect(op.startedAt!.isUtc, isTrue);
  });

  test('los estados son exactamente los del backend', () {
    expect(TransportStatus.all, ['PENDING', 'ASSIGNED', 'READY', 'IN_TRANSIT', 'ARRIVED', 'DELIVERED', 'COMPLETED', 'CANCELLED']);
  });

  test('ApiError se clasifica por código, no con un mensaje genérico', () {
    ApiException e(int s, String c) => ApiException.fromBody(s, {'status': s, 'code': c, 'message': 'm', 'details': [{'field': 'lots[0].deliveredQuantity', 'message': 'supera'}]});
    expect(e(409, 'INVALID_TRANSPORT_TRANSITION').kind, ErrorKind.invalidState);
    expect(e(409, 'INSUFFICIENT_AVAILABLE_QUANTITY').kind, ErrorKind.insufficientQuantity);
    expect(e(409, 'CONCURRENT_MODIFICATION').kind, ErrorKind.concurrency);
    expect(e(409, 'DATA_INTEGRITY_CONFLICT').kind, ErrorKind.concurrency);
    expect(e(409, 'TRANSPORT_OPERATION_ALREADY_EXISTS').kind, ErrorKind.duplicate);
    expect(e(400, 'VALIDATION_ERROR').kind, ErrorKind.validation);
    expect(e(403, 'NOT_AUTHORIZED_RECEIVER').kind, ErrorKind.forbidden);
    expect(e(404, 'TRANSPORT_OPERATION_NOT_FOUND').kind, ErrorKind.notFound);
    expect(e(400, 'VALIDATION_ERROR').details.single.field, 'lots[0].deliveredQuantity');
    expect(ApiException.fromBody(502, null).kind, ErrorKind.server);
  });

  test('sugerencia de receptionStatus coherente con las cantidades (§6.4)', () {
    expect(ReceptionStatus.suggest(600, 600), 'ACCEPTED');
    expect(ReceptionStatus.suggest(600, 600, hasObservations: true), 'ACCEPTED_WITH_OBSERVATIONS');
    expect(ReceptionStatus.suggest(600, 580), 'PARTIAL');
    expect(ReceptionStatus.suggest(600, 0), 'REJECTED');
    expect(DeliveredLotInput('l', 580.12345).toJson(), {'lotId': 'l', 'deliveredQuantity': 580.123});
  });

  group('ObservationInput (§6.3)', () {
    ObservationInput obs({String source = EnvSource.physicalSensor, String scope = EnvScope.cargoCompartment, double value = 6.5, String? sensor = 'LOGGER-01', String? provider}) =>
        ObservationInput(variable: EnvVariable.airTemperature, value: value, scope: scope, sourceType: source, sensorReference: sensor, provider: provider, capturedAt: DateTime.utc(2026, 11, 7));

    test('unidad fija por variable y JSON del contrato', () {
      final j = obs().toJson();
      expect(j['unit'], 'CELSIUS');
      expect(j['clientObservationId'], isNotNull);
      expect(j.containsKey('provider'), isFalse);
      expect(obs().validate(), isEmpty);
    });

    test('reglas de fuente y ámbito', () {
      expect(obs(sensor: null).validate().keys, contains('sensorReference'));
      expect(obs(source: EnvSource.weatherEstimate, sensor: null, provider: 'SENAMHI (estimado)').validate().keys, contains('scope'));
      expect(obs(source: EnvSource.weatherEstimate, scope: EnvScope.outdoorAmbient, sensor: null, provider: 'X').validate(), isEmpty);
      expect(obs(value: 80).validate().keys, contains('value'));
      expect(obs(value: 6.555).validate().keys, contains('value'));
    });
  });
}
