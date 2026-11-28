/// PublicTraceability (contracts/domain-contracts.md §3). Solo campos declarados públicos.
/// Los campos desconocidos se ignoran (los cambios del contrato son aditivos).
class PublicTraceability {
  PublicTraceability({
    required this.lotCode,
    required this.productType,
    required this.variety,
    required this.producerName,
    required this.originLocation,
    required this.productionDate,
    required this.harvestDate,
    required this.quantity,
    required this.unit,
    required this.events,
    required this.genealogy,
    required this.lastUpdatedAt,
  });

  final String lotCode;
  final String productType;
  final String? variety;
  final String producerName;
  final String originLocation;
  final String? productionDate; // YYYY-MM-DD
  final String? harvestDate;
  final num quantity;
  final String unit;
  final List<PublicEvent> events;
  final PublicGenealogy? genealogy;
  final DateTime? lastUpdatedAt;

  factory PublicTraceability.fromJson(Map<String, dynamic> j) {
    final product = (j['product'] as Map?)?.cast<String, dynamic>() ?? const {};
    final origin = (j['origin'] as Map?)?.cast<String, dynamic>() ?? const {};
    final qty = (j['quantity'] as Map?)?.cast<String, dynamic>() ?? const {};
    return PublicTraceability(
      lotCode: j['lotCode'] as String,
      productType: (product['type'] as String?) ?? '—',
      variety: product['variety'] as String?,
      producerName: (origin['publicProducerName'] as String?) ?? '—',
      originLocation: (origin['locationDescription'] as String?) ?? '—',
      productionDate: j['productionDate'] as String?,
      harvestDate: j['harvestDate'] as String?,
      quantity: (qty['value'] as num?) ?? 0,
      unit: (qty['unit'] as String?) ?? '',
      events: ((j['events'] as List?) ?? const [])
          .map((e) => PublicEvent.fromJson((e as Map).cast<String, dynamic>()))
          .toList(),
      genealogy: j['genealogy'] is Map ? PublicGenealogy.fromJson((j['genealogy'] as Map).cast<String, dynamic>()) : null,
      lastUpdatedAt: DateTime.tryParse((j['lastUpdatedAt'] as String?) ?? ''),
    );
  }
}

class PublicEvent {
  PublicEvent({
    required this.type,
    required this.occurredAt,
    required this.description,
    this.locationDescription,
    this.lotCode,
    this.fromLocationDescription,
    this.toLocationDescription,
  });

  final String type;
  final DateTime? occurredAt;
  final String description;
  final String? locationDescription;
  final String? lotCode;
  final String? fromLocationDescription;
  final String? toLocationDescription;

  factory PublicEvent.fromJson(Map<String, dynamic> j) => PublicEvent(
        type: (j['type'] as String?) ?? '',
        occurredAt: DateTime.tryParse((j['occurredAt'] as String?) ?? ''),
        description: (j['description'] as String?) ?? '',
        locationDescription: j['locationDescription'] as String?,
        lotCode: j['lotCode'] as String?,
        fromLocationDescription: j['fromLocationDescription'] as String?,
        toLocationDescription: j['toLocationDescription'] as String?,
      );
}

class PublicGenealogy {
  PublicGenealogy({required this.isSubLot, required this.originalLotCode, required this.lineage, required this.subLotCount});

  final bool isSubLot;
  final String originalLotCode;
  final List<String> lineage;
  final int subLotCount;

  factory PublicGenealogy.fromJson(Map<String, dynamic> j) => PublicGenealogy(
        isSubLot: (j['isSubLot'] as bool?) ?? false,
        originalLotCode: (j['originalLotCode'] as String?) ?? '',
        lineage: ((j['lineage'] as List?) ?? const []).cast<String>(),
        subLotCount: (j['subLotCount'] as num?)?.toInt() ?? 0,
      );
}

// ---- Presentación ----

const _unitLabels = {'KG': 'kg', 'T': 't', 'BOX': 'cajas', 'UNIT': 'unidades'};
String unitLabel(String unit) => _unitLabels[unit] ?? unit;

const _productLabels = {'AVOCADO': 'Palta', 'COFFEE': 'Café', 'CACAO': 'Cacao', 'POTATO': 'Papa', 'MANGO': 'Mango', 'QUINOA': 'Quinua'};

/// Nombre del producto en español si se conoce; si no, el código tal cual (catálogo cerrado pendiente).
String productLabel(String code) => _productLabels[code] ?? code;

const _eventLabels = {
  'LOT_REGISTERED': 'Lote registrado',
  'PRODUCED': 'Producción',
  'HARVESTED': 'Cosecha',
  'RECEIVED': 'Recepción',
  'DISPATCHED': 'Despacho',
  'IN_TRANSIT': 'En tránsito',
  'MOVED': 'Traslado',
  'DELIVERED': 'Entrega',
  'SUBDIVIDED': 'División del lote',
  'CREATED_FROM_SUBDIVISION': 'Creado por división',
  'CORRECTION_RECORDED': 'Corrección',
};
String eventLabel(String type) => _eventLabels[type] ?? type;

String _two(int n) => n.toString().padLeft(2, '0');

/// Fecha calendario YYYY-MM-DD → DD/MM/YYYY.
String formatDate(String? date) {
  if (date == null || date.isEmpty) return '—';
  final p = date.split('-');
  return p.length == 3 ? '${p[2]}/${p[1]}/${p[0]}' : date;
}

/// Instante en hora de Perú (UTC-5, sin horario de verano), independiente de la zona del teléfono.
String formatInstant(DateTime? t) {
  if (t == null) return '—';
  final l = t.toUtc().subtract(const Duration(hours: 5));
  return '${_two(l.day)}/${_two(l.month)}/${l.year} ${_two(l.hour)}:${_two(l.minute)}';
}

String formatQuantity(num value, String unit) {
  final s = value == value.roundToDouble() ? value.toInt().toString() : value.toString();
  return '$s ${unitLabel(unit)}';
}
