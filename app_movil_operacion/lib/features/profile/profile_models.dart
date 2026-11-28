import '../../core/api/api_client.dart';
import '../../core/util/json_utils.dart';

/// Rol con el que el usuario se registró (ADR-044). Determina el mercado y las herramientas que ve la app;
/// cada operación sigue enviando la capacidad concreta con la que actúa.
enum AppRole {
  producer('PRODUCER', 'Productor', 'Publica tus productos y encuentra compradores'),
  carrier('CARRIER', 'Transportista', 'Encuentra cargas y ofrece tu servicio'),
  collector('COLLECTOR', 'Acopiador', 'Publica necesidades y compra productos');

  const AppRole(this.code, this.label, this.tagline);

  final String code;
  final String label;
  final String tagline;

  static AppRole? fromCode(String? c) {
    for (final r in values) {
      if (r.code == c) return r;
    }
    return null;
  }

  /// Rol inferido del tipo de participante (cuentas creadas por el administrador, sin perfil).
  static AppRole fromParticipantType(String? type) => switch (type) {
        'CARRIER' => AppRole.carrier,
        'INTERMEDIARY' => AppRole.collector,
        _ => AppRole.producer,
      };
}

const documentTypes = ['DNI', 'RUC', 'CE'];

String? validateDocument(String type, String number) {
  final n = number.trim();
  return switch (type) {
    'DNI' => RegExp(r'^[0-9]{8}$').hasMatch(n) ? null : 'El DNI tiene 8 dígitos',
    'RUC' => RegExp(r'^[0-9]{11}$').hasMatch(n) ? null : 'El RUC tiene 11 dígitos',
    _ => RegExp(r'^[A-Za-z0-9]{9,12}$').hasMatch(n) ? null : 'De 9 a 12 letras o números',
  };
}

final phonePattern = RegExp(r'^\+?[0-9 ]{7,20}$');
final emailPattern = RegExp(r'^[^@\s]+@[^@\s]+\.[^@\s]+$');

/// `ProfileFields` (contracts/domain-contracts.md §13).
class ProfileFields {
  ProfileFields({
    required this.documentType,
    required this.documentNumber,
    required this.phone,
    required this.locationDescription,
    this.latitude,
    this.longitude,
    this.operationZone,
    this.businessType,
    this.mainProducts = const [],
    this.vehicleType,
    this.vehicleCapacity,
    this.vehicleCapacityUnit,
    this.vehicleDetails,
    this.commercialInfo,
    this.showOnMap = false,
  });

  final String documentType;
  final String documentNumber;
  final String phone;
  final String locationDescription;
  final double? latitude;
  final double? longitude;
  final String? operationZone;
  final String? businessType;
  final List<String> mainProducts;
  final String? vehicleType;
  final double? vehicleCapacity;
  final String? vehicleCapacityUnit;
  final String? vehicleDetails;
  final String? commercialInfo;

  /// Consentimiento para aparecer en el mapa del mercado (ADR-047). Por defecto, no.
  final bool showOnMap;

  factory ProfileFields.fromJson(Map<String, dynamic> j) {
    final loc = j['location'] as Map<String, dynamic>? ?? const {};
    return ProfileFields(
      documentType: j['documentType'] as String,
      documentNumber: j['documentNumber'] as String,
      phone: j['phone'] as String,
      locationDescription: loc['description'] as String? ?? '',
      latitude: parseNum(loc['latitude']),
      longitude: parseNum(loc['longitude']),
      operationZone: j['operationZone'] as String?,
      businessType: j['businessType'] as String?,
      mainProducts: (j['mainProducts'] as List? ?? const []).cast<String>(),
      vehicleType: j['vehicleType'] as String?,
      vehicleCapacity: parseNum(j['vehicleCapacity']),
      vehicleCapacityUnit: j['vehicleCapacityUnit'] as String?,
      vehicleDetails: j['vehicleDetails'] as String?,
      commercialInfo: j['commercialInfo'] as String?,
      showOnMap: j['showOnMap'] as bool? ?? false,
    );
  }

  Map<String, dynamic> toJson() => {
        'documentType': documentType,
        'documentNumber': documentNumber.trim(),
        'phone': phone.trim(),
        'location': {'description': locationDescription.trim(), 'latitude': latitude, 'longitude': longitude},
        'operationZone': _blank(operationZone),
        'businessType': _blank(businessType),
        'mainProducts': mainProducts,
        'vehicleType': _blank(vehicleType),
        'vehicleCapacity': vehicleCapacity,
        'vehicleCapacityUnit': vehicleCapacity == null ? null : vehicleCapacityUnit,
        'vehicleDetails': _blank(vehicleDetails),
        'commercialInfo': _blank(commercialInfo),
        'showOnMap': showOnMap,
      };

  static String? _blank(String? s) => s == null || s.trim().isEmpty ? null : s.trim();

  /// Mismas reglas por rol que el backend (ProfileService.validate). Claves = campo del contrato.
  Map<String, String> validate(AppRole role) {
    final e = <String, String>{};
    final doc = validateDocument(documentType, documentNumber);
    if (doc != null) e['documentNumber'] = doc;
    if (!phonePattern.hasMatch(phone.trim())) e['phone'] = '7 a 20 dígitos; puede empezar con +';
    if (locationDescription.trim().isEmpty) e['location'] = 'Indica tu ubicación';
    bool blank(String? s) => s == null || s.trim().isEmpty;
    switch (role) {
      case AppRole.producer:
        if (blank(operationZone)) e['operationZone'] = 'Indica tu zona de producción';
        if (mainProducts.isEmpty) e['mainProducts'] = 'Elige al menos un producto';
      case AppRole.carrier:
        if (blank(operationZone)) e['operationZone'] = 'Indica tu zona de operación';
        if (blank(vehicleType)) e['vehicleType'] = 'Indica el tipo de vehículo';
        if (vehicleCapacity == null || vehicleCapacity! <= 0) e['vehicleCapacity'] = 'Capacidad mayor que 0';
      case AppRole.collector:
        if (blank(businessType)) e['businessType'] = 'Indica el tipo de negocio';
        if (mainProducts.isEmpty) e['mainProducts'] = 'Elige al menos un producto que compras';
    }
    return e;
  }
}

/// `ProfileResponse` de `GET/PUT /api/v1/profile`.
class Profile {
  Profile({
    required this.participantId,
    required this.displayName,
    required this.participantType,
    required this.capabilities,
    required this.username,
    this.registrationRole,
    this.email,
    this.fields,
    this.reputation,
  });

  final String participantId;
  final String displayName;
  final String participantType;
  final List<String> capabilities;
  final String username;
  final String? registrationRole;
  final String? email;

  /// Nulo si la cuenta la creó el administrador y aún no se completó el perfil.
  final ProfileFields? fields;

  /// El backend todavía no calcula reputación: siempre nulo.
  final double? reputation;

  AppRole get role => AppRole.fromCode(registrationRole) ?? AppRole.fromParticipantType(participantType);

  factory Profile.fromJson(Map<String, dynamic> j) => Profile(
        participantId: j['participantId'] as String,
        displayName: j['displayName'] as String,
        participantType: j['participantType'] as String,
        capabilities: (j['capabilities'] as List? ?? const []).cast<String>(),
        username: j['username'] as String? ?? '',
        registrationRole: j['registrationRole'] as String?,
        email: j['email'] as String?,
        fields: j['profile'] == null ? null : ProfileFields.fromJson(j['profile'] as Map<String, dynamic>),
        reputation: parseNum(j['reputation']),
      );
}

/// Datos del formulario de registro (`POST /api/v1/auth/register`).
class RegisterInput {
  RegisterInput({required this.role, required this.displayName, required this.email, required this.password, required this.fields});

  final AppRole role;
  final String displayName;
  final String email;
  final String password;
  final ProfileFields fields;

  Map<String, dynamic> toJson() => {
        'role': role.code,
        'displayName': displayName.trim(),
        'email': email.trim(),
        'password': password,
        'profile': fields.toJson(),
      };
}

class ProfileApi {
  ProfileApi(this._api);

  final ApiClient _api;

  Future<Profile> get() async => Profile.fromJson(await _api.get('/profile') as Map<String, dynamic>);

  Future<Profile> update({required String displayName, String? email, required ProfileFields fields}) async =>
      Profile.fromJson(await _api.put('/profile', {
        'displayName': displayName.trim(),
        'email': email?.trim(),
        'profile': fields.toJson(),
      }) as Map<String, dynamic>);
}
