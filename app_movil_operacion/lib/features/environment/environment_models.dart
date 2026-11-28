import '../../core/api/api_client.dart';
import '../../core/util/json_utils.dart';
import '../tracking/tracking_models.dart';
import '../transport/transport_models.dart';

/// Vocabulario de `EnvironmentalObservation` (contracts §6.3). Separado del GPS.
class EnvVariable {
  EnvVariable._();
  static const airTemperature = 'AIR_TEMPERATURE';
  static const relativeHumidity = 'RELATIVE_HUMIDITY';
  static const all = [airTemperature, relativeHumidity];

  /// Unidad fija por variable.
  static String unitFor(String v) => v == airTemperature ? 'CELSIUS' : 'PERCENT';
  static double min(String v) => v == airTemperature ? -50 : 0;
  static double max(String v) => v == airTemperature ? 70 : 100;
  static String label(String v) => v == airTemperature ? 'Temperatura del aire' : 'Humedad relativa';
  static String unitLabel(String u) => u == 'CELSIUS' ? '°C' : '%';
}

class EnvSource {
  EnvSource._();
  static const physicalSensor = 'PHYSICAL_SENSOR';
  static const manualReading = 'MANUAL_READING';
  static const weatherEstimate = 'WEATHER_ESTIMATE';
  static const all = [physicalSensor, manualReading, weatherEstimate];

  static String label(String s) => switch (s) {
        physicalSensor => 'Sensor físico (registrador/logger)',
        manualReading => 'Lectura manual con instrumento',
        weatherEstimate => 'Estimación meteorológica',
        _ => s,
      };
}

class EnvScope {
  EnvScope._();
  static const outdoorAmbient = 'OUTDOOR_AMBIENT';
  static const cargoCompartment = 'CARGO_COMPARTMENT';
  static const all = [outdoorAmbient, cargoCompartment];

  static String label(String s) => switch (s) {
        outdoorAmbient => 'Ambiente exterior',
        cargoCompartment => 'Aire del compartimento de carga',
        _ => s,
      };
}

/// Observación a enviar. `clientObservationId` se genera una vez y se conserva en los reintentos
/// (el backend es idempotente con ese id).
class ObservationInput {
  ObservationInput({
    String? clientObservationId,
    required this.variable,
    required this.value,
    required this.scope,
    required this.sourceType,
    this.sensorReference,
    this.provider,
    required this.capturedAt,
    this.latitude,
    this.longitude,
  }) : clientObservationId = clientObservationId ?? uuidV4();

  final String clientObservationId;
  final String variable;
  final double value;
  final String scope;
  final String sourceType;
  final String? sensorReference;
  final String? provider;
  final DateTime capturedAt;
  final double? latitude;
  final double? longitude;

  String get unit => EnvVariable.unitFor(variable);

  /// Reglas del contrato §6.3 replicadas para avisar antes de enviar (el backend vuelve a validar).
  Map<String, String> validate() {
    final e = <String, String>{};
    if (value < EnvVariable.min(variable) || value > EnvVariable.max(variable)) {
      e['value'] = 'Debe estar entre ${EnvVariable.min(variable)} y ${EnvVariable.max(variable)} ${EnvVariable.unitLabel(unit)}';
    }
    if ((value * 100).roundToDouble() != value * 100) e['value'] = 'Máximo 2 decimales';
    if (sourceType == EnvSource.physicalSensor && (sensorReference == null || sensorReference!.trim().isEmpty)) {
      e['sensorReference'] = 'Obligatorio para un sensor físico';
    }
    if (sourceType == EnvSource.weatherEstimate) {
      if (provider == null || provider!.trim().isEmpty) e['provider'] = 'Indica el proveedor de la estimación';
      if (scope != EnvScope.outdoorAmbient) e['scope'] = 'Una estimación meteorológica solo describe el ambiente exterior';
      if (sensorReference != null && sensorReference!.trim().isNotEmpty) e['sensorReference'] = 'No aplica a una estimación';
    }
    if ((latitude == null) != (longitude == null)) e['latitude'] = 'Latitud y longitud van juntas';
    return e;
  }

  Map<String, dynamic> toJson() => {
        'clientObservationId': clientObservationId,
        'variable': variable,
        'value': value,
        'unit': unit,
        'scope': scope,
        'sourceType': sourceType,
        if (sensorReference != null && sensorReference!.trim().isNotEmpty) 'sensorReference': sensorReference!.trim(),
        if (provider != null && provider!.trim().isNotEmpty) 'provider': provider!.trim(),
        'capturedAt': toIsoUtc(capturedAt),
        if (latitude != null) 'latitude': latitude,
        if (longitude != null) 'longitude': longitude,
      };
}

/// `ObservationResponse`. `interpretation` es el texto del backend que aclara que no es la
/// temperatura interna del producto; se muestra siempre junto al valor.
class EnvironmentalObservation {
  EnvironmentalObservation({
    required this.id,
    required this.variable,
    required this.value,
    required this.unit,
    required this.scope,
    required this.sourceType,
    required this.measured,
    this.sensorReference,
    this.provider,
    required this.capturedAt,
    this.receivedAt,
    this.latitude,
    this.longitude,
    required this.interpretation,
  });

  final String id;
  final String variable;
  final double value;
  final String unit;
  final String scope;
  final String sourceType;
  final bool measured;
  final String? sensorReference;
  final String? provider;
  final DateTime capturedAt;
  final DateTime? receivedAt;
  final double? latitude;
  final double? longitude;
  final String interpretation;

  factory EnvironmentalObservation.fromJson(Map<String, dynamic> j) => EnvironmentalObservation(
        id: j['id'] as String,
        variable: j['variable'] as String,
        value: parseNumReq(j['value']),
        unit: j['unit'] as String,
        scope: j['scope'] as String,
        sourceType: j['sourceType'] as String,
        measured: j['measured'] as bool? ?? false,
        sensorReference: j['sensorReference'] as String?,
        provider: j['provider'] as String?,
        capturedAt: parseInstant(j['capturedAt'])!,
        receivedAt: parseInstant(j['receivedAt']),
        latitude: parseNum(j['latitude']),
        longitude: parseNum(j['longitude']),
        interpretation: j['interpretation'] as String? ?? '',
      );
}

class EnvironmentApi {
  EnvironmentApi(this._api);

  final ApiClient _api;

  /// `POST .../environmental-observations` (1..500). Idempotente por `clientObservationId`.
  Future<BatchResult> send(String operationId, List<ObservationInput> observations) async {
    final body = await _api.post('/transport-operations/$operationId/environmental-observations', {
      'observations': observations.map((o) => o.toJson()).toList(),
    });
    return BatchResult.fromJson(body as Map<String, dynamic>);
  }

  Future<PageResult<EnvironmentalObservation>> list(String operationId, {String? variable, String? sourceType, String? scope, int size = 100}) async {
    final body = await _api.get('/transport-operations/$operationId/environmental-observations',
        query: {'variable': variable, 'sourceType': sourceType, 'scope': scope, 'size': size});
    return PageResult.fromJson(body as Map<String, dynamic>, EnvironmentalObservation.fromJson);
  }
}
