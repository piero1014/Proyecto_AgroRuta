import '../../core/api/api_client.dart';
import '../../core/util/json_utils.dart';
import '../transport/transport_models.dart' show PageResult;

/// Unidades del contrato (§2.1). Ampliarlas requiere actualizar el contrato.
const lotUnits = ['KG', 'T', 'BOX', 'UNIT'];

final _codePattern = RegExp(r'^[A-Z][A-Z0-9_]*$');

/// Cuerpo de `POST /api/v1/lots` (CreateLotRequest, §2.1). La app replica las reglas del contrato solo
/// para avisar antes de enviar; el backend es quien valida y su rechazo siempre se muestra.
class CreateLotInput {
  CreateLotInput({
    required this.productType,
    this.variety,
    required this.quantity,
    required this.unit,
    required this.locationDescription,
    this.latitude,
    this.longitude,
    required this.producerName,
    this.productionDate,
    this.harvestDate,
  });

  final String productType;
  final String? variety;
  final double? quantity;
  final String unit;
  final String locationDescription;
  final double? latitude;
  final double? longitude;
  final String producerName;
  final DateTime? productionDate; // fecha calendario (solo año/mes/día)
  final DateTime? harvestDate;

  /// Errores por campo (nombres del contrato). Vacío = válido. [today] = fecha local de hoy.
  Map<String, String> validate({DateTime? today}) {
    final e = <String, String>{};
    final now = today ?? DateTime.now();
    final todayDate = DateTime(now.year, now.month, now.day);
    if (productType.isEmpty) {
      e['productType'] = 'Obligatorio';
    } else if (productType.length > 50 || !_codePattern.hasMatch(productType)) {
      e['productType'] = 'Código en mayúsculas (p. ej. AVOCADO), máx. 50';
    }
    final v = variety;
    if (v != null && v.isNotEmpty && (v.length > 50 || !_codePattern.hasMatch(v))) {
      e['variety'] = 'Código en mayúsculas (p. ej. HASS), máx. 50';
    }
    final q = quantity;
    if (q == null || q <= 0) {
      e['quantity'] = 'Debe ser mayor que 0';
    } else if (q >= 1e11 || round3(q) != q) {
      e['quantity'] = 'Hasta 11 enteros y 3 decimales';
    }
    if (!lotUnits.contains(unit)) e['unit'] = 'Unidad no válida';
    if (locationDescription.trim().isEmpty) {
      e['productionLocation.description'] = 'Obligatorio';
    } else if (locationDescription.length > 255) {
      e['productionLocation.description'] = 'Máx. 255 caracteres';
    }
    if ((latitude == null) != (longitude == null)) {
      e['productionLocation.latitude'] = 'Envía latitud y longitud juntas, o ninguna';
    } else if (latitude != null && (latitude! < -90 || latitude! > 90 || longitude! < -180 || longitude! > 180)) {
      e['productionLocation.latitude'] = 'Coordenadas fuera de rango';
    }
    if (producerName.trim().isEmpty) {
      e['producerName'] = 'Obligatorio';
    } else if (producerName.length > 150) {
      e['producerName'] = 'Máx. 150 caracteres';
    }
    if (productionDate == null && harvestDate == null) {
      e['harvestDate'] = 'Indica la fecha de cosecha o de producción';
    }
    for (final (field, d) in [('productionDate', productionDate), ('harvestDate', harvestDate)]) {
      if (d != null && DateTime(d.year, d.month, d.day).isAfter(todayDate)) e[field] = 'No puede ser futura';
    }
    return e;
  }

  Map<String, dynamic> toJson() => {
        'productType': productType,
        if (variety != null && variety!.isNotEmpty) 'variety': variety,
        'quantity': quantity,
        'unit': unit,
        'productionLocation': {
          'description': locationDescription.trim(),
          if (latitude != null) 'latitude': latitude,
          if (longitude != null) 'longitude': longitude,
        },
        'producerName': producerName.trim(),
        if (productionDate != null) 'productionDate': formatCalendarDate(productionDate!),
        if (harvestDate != null) 'harvestDate': formatCalendarDate(harvestDate!),
      };
}

String formatCalendarDate(DateTime d) =>
    '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';

/// LotResponse (§2.1 + campos aditivos de Sprint 2/3).
class Lot {
  Lot({
    required this.id,
    required this.code,
    required this.productType,
    this.variety,
    required this.quantity,
    required this.unit,
    required this.locationDescription,
    required this.producerName,
    this.productionDate,
    this.harvestDate,
    required this.createdAt,
    this.parentLotId,
    required this.traceabilityStatus,
    this.publicTraceabilityUrl,
    this.availableQuantity,
    this.registeredByParticipantId,
  });

  final String id;
  final String code;
  final String productType;
  final String? variety;
  final double quantity;
  final String unit;
  final String locationDescription;
  final String producerName;
  final String? productionDate;
  final String? harvestDate;
  final DateTime createdAt;
  final String? parentLotId;
  final String traceabilityStatus;

  /// Contenido exacto del QR. Solo en LotResponse (no en el listado); puede ser null.
  final String? publicTraceabilityUrl;
  final double? availableQuantity;

  /// Participante autenticado que registró el lote (Sprint 5); nulo en lotes anteriores.
  final String? registeredByParticipantId;

  bool get isSubLot => parentLotId != null;

  factory Lot.fromJson(Map<String, dynamic> j) => Lot(
        id: j['id'] as String,
        code: j['code'] as String,
        productType: j['productType'] as String,
        variety: j['variety'] as String?,
        quantity: parseNumReq(j['quantity']),
        unit: j['unit'] as String,
        locationDescription: ((j['productionLocation'] as Map?)?['description'] as String?) ?? (j['locationDescription'] as String?) ?? '',
        producerName: j['producerName'] as String? ?? '',
        productionDate: j['productionDate'] as String?,
        harvestDate: j['harvestDate'] as String?,
        createdAt: parseInstant(j['createdAt'])!,
        parentLotId: j['parentLotId'] as String?,
        traceabilityStatus: j['traceabilityStatus'] as String? ?? '',
        publicTraceabilityUrl: j['publicTraceabilityUrl'] as String?,
        availableQuantity: parseNum(j['availableQuantity']),
        registeredByParticipantId: j['registeredByParticipantId'] as String?,
      );
}

/// POST/GET /api/v1/lots (Sprint 1).
class LotApi {
  LotApi(this._api);

  final ApiClient _api;

  Future<Lot> create(CreateLotInput input) async => Lot.fromJson(await _api.post('/lots', input.toJson()) as Map<String, dynamic>);

  Future<Lot> get(String id) async => Lot.fromJson(await _api.get('/lots/$id') as Map<String, dynamic>);

  Future<PageResult<Lot>> list({int page = 0, int size = 20}) async =>
      PageResult.fromJson(await _api.get('/lots', query: {'page': page, 'size': size}) as Map<String, dynamic>, Lot.fromJson);
}
