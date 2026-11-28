import '../../core/api/api_client.dart';
import '../../core/util/json_utils.dart';

/// `UserResponse` (contracts/domain-contracts.md §11). La app operativa solo admite el rol OPERATOR.
class AuthUser {
  AuthUser({
    required this.id,
    required this.username,
    required this.role,
    this.participantId,
    this.participantDisplayName,
  });

  final String id;
  final String username;
  final String role;
  final String? participantId;
  final String? participantDisplayName;

  bool get isOperator => role == 'OPERATOR' && participantId != null;

  factory AuthUser.fromJson(Map<String, dynamic> j) => AuthUser(
        id: j['id'] as String,
        username: j['username'] as String,
        role: j['role'] as String,
        participantId: j['participantId'] as String?,
        participantDisplayName: j['participantDisplayName'] as String?,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'username': username,
        'role': role,
        'participantId': participantId,
        'participantDisplayName': participantDisplayName,
      };
}

class LoginResult {
  LoginResult({required this.accessToken, required this.expiresAt, required this.user});

  final String accessToken;
  final DateTime? expiresAt;
  final AuthUser user;

  factory LoginResult.fromJson(Map<String, dynamic> j) => LoginResult(
        accessToken: j['accessToken'] as String,
        expiresAt: parseInstant(j['expiresAt']),
        user: AuthUser.fromJson(j['user'] as Map<String, dynamic>),
      );
}

/// `POST /api/v1/auth/login`, `POST /api/v1/auth/register` y `GET /api/v1/auth/me`.
class AuthApi {
  AuthApi(this._api);

  final ApiClient _api;

  Future<LoginResult> login(String username, String password) async =>
      LoginResult.fromJson(await _api.post('/auth/login', {'username': username.trim(), 'password': password}) as Map<String, dynamic>);

  /// `POST /api/v1/auth/register` (ADR-044): devuelve el mismo cuerpo que el login (sesión iniciada).
  Future<LoginResult> register(Map<String, dynamic> body) async =>
      LoginResult.fromJson(await _api.post('/auth/register', body) as Map<String, dynamic>);

  Future<AuthUser> me() async => AuthUser.fromJson(await _api.get('/auth/me') as Map<String, dynamic>);
}

/// La cuenta no es de operador: esta app no la admite (el administrador y el regulador usan la web).
class NotOperatorAccountException implements Exception {
  @override
  String toString() =>
      'Esta app es para cuentas de operador (productor, intermediario o transportista). Administradores y reguladores usan la web.';
}
