import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;

import 'public_traceability.dart';

/// URL del backend. Prioridad: valor cambiado en la app (solo en memoria) > `--dart-define=API_BASE_URL`
/// > `http://localhost:8080`. Con teléfono por USB: `adb reverse tcp:8081 tcp:8081` y
/// `--dart-define=API_BASE_URL=http://localhost:8081`.
class AppConfig {
  static const String _defined = String.fromEnvironment('API_BASE_URL', defaultValue: 'http://localhost:8080');
  static String? _override;

  static String get apiBaseUrl => (_override ?? _defined).replaceAll(RegExp(r'/+$'), '');
  static set apiBaseUrl(String value) => _override = value.trim().isEmpty ? null : value.trim();
}

/// Token público del QR: último segmento de `.../lote/<publicToken>` (contracts §2.1).
/// Acepta la URL completa o el token solo. Devuelve null si no tiene el formato del contrato.
String? extractPublicToken(String input) {
  final raw = input.trim();
  if (raw.isEmpty) return null;
  var candidate = raw;
  final uri = Uri.tryParse(raw);
  if (uri != null && uri.hasScheme && (uri.scheme == 'http' || uri.scheme == 'https')) {
    final segments = uri.pathSegments.where((s) => s.isNotEmpty).toList();
    candidate = segments.isEmpty ? '' : segments.last;
  }
  return RegExp(r'^[A-Za-z0-9_-]{20,128}$').hasMatch(candidate) ? candidate : null;
}

sealed class LookupFailure implements Exception {
  const LookupFailure();
  String get message;
}

/// 404 PUBLIC_TRACEABILITY_NOT_FOUND: token inexistente, revocado o mal formado (misma respuesta).
class NotFoundFailure extends LookupFailure {
  const NotFoundFailure();
  @override
  String get message => 'No existe información pública para este código. El QR puede no ser válido o haber sido revocado.';
}

class NetworkFailure extends LookupFailure {
  const NetworkFailure(this.detail);
  final String detail;
  @override
  String get message => 'No se pudo conectar con el servidor. Revisa tu conexión e inténtalo de nuevo.';
}

class ServerFailure extends LookupFailure {
  const ServerFailure(this.status, this.code, this.serverMessage);
  final int status;
  final String code;
  final String serverMessage;
  @override
  String get message => 'El servidor respondió con un error ($status $code). Inténtalo más tarde.';
}

/// Único endpoint que consume esta app: GET /api/v1/public/traceability/{token} (público, sin autenticación).
class PublicTraceabilityApi {
  PublicTraceabilityApi({http.Client? client, String Function()? baseUrl, this.timeout = const Duration(seconds: 20)})
      : _client = client ?? http.Client(),
        _baseUrl = baseUrl ?? (() => AppConfig.apiBaseUrl);

  final http.Client _client;
  final String Function() _baseUrl;
  final Duration timeout;

  Future<PublicTraceability> fetch(String token) async {
    final uri = Uri.parse('${_baseUrl()}/api/v1/public/traceability/${Uri.encodeComponent(token)}');
    http.Response res;
    try {
      res = await _client.get(uri, headers: {'Accept': 'application/json'}).timeout(timeout);
    } on SocketException catch (e) {
      throw NetworkFailure(e.message);
    } on TimeoutException {
      throw const NetworkFailure('tiempo de espera agotado');
    } on http.ClientException catch (e) {
      throw NetworkFailure(e.message);
    }
    final body = utf8.decode(res.bodyBytes);
    if (res.statusCode == 200) {
      return PublicTraceability.fromJson(jsonDecode(body) as Map<String, dynamic>);
    }
    String code = 'HTTP_${res.statusCode}', msg = '';
    try {
      final j = jsonDecode(body) as Map<String, dynamic>;
      code = (j['code'] as String?) ?? code;
      msg = (j['message'] as String?) ?? '';
    } catch (_) {}
    if (res.statusCode == 404 || code == 'PUBLIC_TRACEABILITY_NOT_FOUND') throw const NotFoundFailure();
    throw ServerFailure(res.statusCode, code, msg);
  }
}
