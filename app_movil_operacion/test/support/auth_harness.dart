/// Arnés de autenticación para las pruebas de integración (Sprint 5, ADR-042).
///
/// Las pruebas actúan como varios participantes. Este `http.Client`:
///  - inicia sesión como administrador (variables AGRORUTA_ADMIN_USER / AGRORUTA_ADMIN_PASSWORD);
///  - cuando la prueba crea un participante (POST /participants) le crea una cuenta OPERATOR y guarda su token;
///  - agrega a cada petición el token adecuado: el del participante del campo de identidad del cuerpo
///    (participantId, sellerParticipantId, ...), el del `participantId` de la consulta, el del transportista
///    para GPS/observaciones, el del productor para lotes, o el del administrador para otras lecturas.
/// Mismo criterio que backend/scripts/agroruta_auth.py.
library;

import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:http/http.dart' as http;

const _identityFields = [
  'participantId',
  'sellerParticipantId',
  'buyerParticipantId',
  'requesterParticipantId',
  'carrierParticipantId',
  'receiverParticipantId',
];

class AuthHarness extends http.BaseClient {
  AuthHarness._(this.baseUrl, this._inner);

  final String baseUrl;
  final http.Client _inner;
  late final String adminToken;
  final Map<String, String> tokens = {};
  final Map<String, String> lastByType = {};

  static Future<AuthHarness> connect(String baseUrl) async {
    final user = Platform.environment['AGRORUTA_ADMIN_USER'];
    final password = Platform.environment['AGRORUTA_ADMIN_PASSWORD'];
    if (user == null || password == null) {
      throw StateError('Defina AGRORUTA_ADMIN_USER y AGRORUTA_ADMIN_PASSWORD (cuenta ADMIN del backend)');
    }
    final h = AuthHarness._(baseUrl, http.Client());
    h.adminToken = await h._login(user, password);
    return h;
  }

  Future<String> _login(String username, String password) async {
    final res = await _inner.post(Uri.parse('$baseUrl/api/v1/auth/login'),
        headers: {'Content-Type': 'application/json'}, body: jsonEncode({'username': username, 'password': password}));
    if (res.statusCode != 200) throw StateError('login $username: ${res.statusCode} ${res.body}');
    return (jsonDecode(res.body) as Map<String, dynamic>)['accessToken'] as String;
  }

  Future<void> _registerOperator(Map<String, dynamic> participant) async {
    final pid = participant['id'] as String;
    final rnd = Random.secure();
    final username = 'it-${pid.substring(0, 8)}-${rnd.nextInt(1 << 16).toRadixString(16)}';
    final password = List.generate(20, (_) => 'abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789'[rnd.nextInt(55)]).join();
    final res = await _inner.post(Uri.parse('$baseUrl/api/v1/users'),
        headers: {'Content-Type': 'application/json', 'Authorization': 'Bearer $adminToken'},
        body: jsonEncode({'username': username, 'password': password, 'role': 'OPERATOR', 'participantId': pid}));
    if (res.statusCode != 201) throw StateError('crear cuenta de $pid: ${res.statusCode} ${res.body}');
    tokens[pid] = await _login(username, password);
    lastByType[participant['participantType'] as String] = pid;
  }

  String? _tokenFor(http.BaseRequest req, String? body) {
    final path = req.url.path;
    if (path.startsWith('/api/v1/public/') || path == '/api/v1/auth/login') return null;
    if (req.method == 'GET') {
      final scope = req.url.queryParameters['participantId'];
      return tokens[scope] ?? adminToken;
    }
    if (path == '/api/v1/participants' || path.startsWith('/api/v1/users')) return adminToken;
    if (body != null && body.isNotEmpty) {
      final decoded = jsonDecode(body);
      if (decoded is Map<String, dynamic>) {
        for (final f in _identityFields) {
          final t = tokens[decoded[f]];
          if (t != null) return t;
        }
      }
    }
    if (path.contains('/tracking-points') || path.contains('/environmental-observations')) {
      final carrier = lastByType['CARRIER'];
      if (carrier != null) return tokens[carrier];
    }
    final producer = lastByType['PRODUCER'] ?? lastByType['INTERMEDIARY'];
    return producer == null ? adminToken : tokens[producer];
  }

  @override
  Future<http.StreamedResponse> send(http.BaseRequest request) async {
    String? body;
    if (request is http.Request) body = request.body;
    final token = _tokenFor(request, body);
    if (token != null) request.headers['Authorization'] = 'Bearer $token';
    final response = await _inner.send(request);
    if (request.method == 'POST' && request.url.path == '/api/v1/participants' && response.statusCode == 201) {
      final bytes = await response.stream.toBytes();
      await _registerOperator(jsonDecode(utf8.decode(bytes)) as Map<String, dynamic>);
      return http.StreamedResponse(Stream.value(bytes), response.statusCode,
          headers: response.headers, request: response.request, reasonPhrase: response.reasonPhrase);
    }
    return response;
  }

  @override
  void close() => _inner.close();
}
