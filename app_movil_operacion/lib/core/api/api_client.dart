import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;

import '../config/app_config.dart';
import 'api_exception.dart';

/// Cliente HTTP JSON común. Resuelve la URL base en cada llamada desde [AppConfig] (o el proveedor
/// recibido), así un cambio en "Configuración" aplica sin reiniciar la app.
class ApiClient {
  ApiClient({
    http.Client? httpClient,
    String Function()? baseUrl,
    Duration? timeout,
    this.accessToken,
    this.onUnauthorized,
  })  : _http = httpClient ?? http.Client(),
        _baseUrl = baseUrl ?? (() => AppConfig.apiBaseUrl),
        _timeout = timeout ?? AppConfig.requestTimeout;

  final http.Client _http;
  final String Function() _baseUrl;
  final Duration _timeout;

  /// Token de acceso vigente (Sprint 5, ADR-042). Se envía como `Authorization: Bearer`.
  String? Function()? accessToken;

  /// Se invoca ante un 401 de un endpoint protegido (token vencido o cuenta deshabilitada).
  void Function()? onUnauthorized;

  Uri uri(String path, [Map<String, Object?>? query]) {
    final q = <String, String>{};
    query?.forEach((k, v) {
      if (v != null && v.toString().isNotEmpty) q[k] = v.toString();
    });
    final base = Uri.parse('${_baseUrl()}${AppConfig.apiPrefix}$path');
    return q.isEmpty ? base : base.replace(queryParameters: q);
  }

  Future<dynamic> get(String path, {Map<String, Object?>? query}) =>
      _send(() => _http.get(uri(path, query), headers: _headers()));

  Future<dynamic> post(String path, [Object? body]) => _send(
        () => _http.post(uri(path), headers: _headers(), body: jsonEncode(body ?? const {})),
      );

  Future<dynamic> put(String path, [Object? body]) => _send(
        () => _http.put(uri(path), headers: _headers(), body: jsonEncode(body ?? const {})),
      );

  Map<String, String> _headers() {
    final token = accessToken?.call();
    return {
      'Content-Type': 'application/json; charset=utf-8',
      'Accept': 'application/json',
      if (token != null && token.isNotEmpty) 'Authorization': 'Bearer $token',
    };
  }

  Future<dynamic> _send(Future<http.Response> Function() request) async {
    http.Response response;
    try {
      response = await request().timeout(_timeout);
    } on SocketException catch (e) {
      throw NetworkException(e);
    } on TimeoutException catch (e) {
      throw NetworkException(e);
    } on http.ClientException catch (e) {
      throw NetworkException(e);
    } on HandshakeException catch (e) {
      throw NetworkException(e);
    }

    final text = utf8.decode(response.bodyBytes);
    Object? body;
    if (text.isNotEmpty) {
      try {
        body = jsonDecode(text);
      } on FormatException {
        body = null;
      }
    }
    if (response.statusCode >= 200 && response.statusCode < 300) {
      return body;
    }
    final error = ApiException.fromBody(response.statusCode, body);
    if (response.statusCode == 401 && error.code != 'INVALID_CREDENTIALS') onUnauthorized?.call();
    throw error;
  }

  void close() => _http.close();
}
