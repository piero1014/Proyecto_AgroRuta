import 'dart:convert';

import 'package:agroruta_operacion/app_services.dart';
import 'package:agroruta_operacion/core/api/api_client.dart';
import 'package:agroruta_operacion/core/api/api_exception.dart';
import 'package:agroruta_operacion/core/storage/local_database.dart';
import 'package:agroruta_operacion/features/auth/auth_api.dart';
import 'package:agroruta_operacion/features/participants/participant.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'support/test_db.dart';

const pid = '7b1d1c3e-0000-4000-8000-0000000000aa';

Map<String, dynamic> loginBody(String role, {String? participantId}) => {
      'accessToken': 'tok-$role',
      'tokenType': 'Bearer',
      'expiresAt': DateTime.now().toUtc().add(const Duration(hours: 8)).toIso8601String(),
      'user': {'id': 'u-$role', 'username': 'usuario', 'role': role, 'participantId': participantId, 'participantDisplayName': 'Transportes Andinos'},
    };

void main() {
  late LocalDatabase db;
  late List<http.Request> calls;
  late String role;
  late int meStatus;

  setUp(() async {
    db = await openTestDatabase();
    calls = [];
    role = 'OPERATOR';
    meStatus = 200;
  });
  tearDown(() => db.close());

  (Session, ApiClient) build() {
    final client = MockClient((req) async {
      calls.add(req);
      if (req.url.path == '/api/v1/auth/login') {
        final body = jsonDecode(req.body) as Map<String, dynamic>;
        if (body['password'] != 'Clave-Segura-1') {
          return http.Response(jsonEncode({'status': 401, 'code': 'INVALID_CREDENTIALS', 'message': 'Usuario o contrasena incorrectos'}), 401);
        }
        return http.Response(jsonEncode(loginBody(role, participantId: role == 'OPERATOR' ? pid : null)), 200);
      }
      if (req.url.path == '/api/v1/participants/$pid') {
        if (meStatus == 401) return http.Response(jsonEncode({'status': 401, 'code': 'UNAUTHENTICATED', 'message': 'x'}), 401);
        return http.Response(jsonEncode({'id': pid, 'displayName': 'Transportes Andinos', 'participantType': 'CARRIER',
          'capabilities': ['CARRIER'], 'status': 'ACTIVE', 'registeredAt': '2026-11-09T00:00:00Z'}), 200);
      }
      return http.Response('{}', 404);
    });
    final api = ApiClient(httpClient: client, baseUrl: () => 'http://backend.test');
    final session = Session(db, ParticipantsApi(api), AuthApi(api));
    api.accessToken = () => session.accessToken;
    api.onUnauthorized = () {
      if (session.isLoggedIn) session.logout();
    };
    return (session, api);
  }

  test('login de operador: guarda token y participante, y envía Authorization en las siguientes peticiones', () async {
    final (session, _) = build();
    await session.login('usuario', 'Clave-Segura-1');
    expect(session.isLoggedIn, isTrue);
    expect(session.participantId, pid);
    expect(session.participant!.displayName, 'Transportes Andinos');
    expect(calls.first.headers.containsKey('Authorization'), isFalse, reason: 'el login no lleva token');
    expect(calls.last.headers['Authorization'], 'Bearer tok-OPERATOR');
    expect(await db.getSetting(SettingKeys.accessToken), 'tok-OPERATOR');

    // Al reabrir la app, la sesión se restaura desde SQLite.
    final (restored, _) = build();
    await restored.load();
    expect(restored.isLoggedIn, isTrue);
    expect(restored.participantId, pid);
  });

  test('credenciales incorrectas: ApiException INVALID_CREDENTIALS y no queda sesión', () async {
    final (session, _) = build();
    await expectLater(session.login('usuario', 'mala'),
        throwsA(isA<ApiException>().having((e) => e.code, 'code', 'INVALID_CREDENTIALS').having((e) => e.kind, 'kind', ErrorKind.unauthorized)));
    expect(session.isLoggedIn, isFalse);
  });

  test('las cuentas ADMIN o REGULATOR no pueden usar la app operativa', () async {
    role = 'REGULATOR';
    final (session, _) = build();
    await expectLater(session.login('usuario', 'Clave-Segura-1'), throwsA(isA<NotOperatorAccountException>()));
    expect(session.isLoggedIn, isFalse);
    expect(await db.getSetting(SettingKeys.accessToken), isNull);
  });

  test('un 401 de un endpoint protegido (token vencido o cuenta deshabilitada) cierra la sesión', () async {
    final (session, api) = build();
    await session.login('usuario', 'Clave-Segura-1');
    meStatus = 401;
    await expectLater(ParticipantsApi(api).get(pid), throwsA(isA<ApiException>()));
    expect(session.isLoggedIn, isFalse);
    await Future<void>.delayed(const Duration(milliseconds: 100)); // logout escribe en SQLite de forma asíncrona
    expect(await db.getSetting(SettingKeys.accessToken), isNull);
  });

  test('una sesión guardada con token vencido no se restaura', () async {
    await db.setSetting(SettingKeys.accessToken, 'viejo');
    await db.setSetting(SettingKeys.accessTokenExpiresAt, DateTime.utc(2020).toIso8601String());
    await db.setSetting(SettingKeys.authUser, jsonEncode({'id': 'u', 'username': 'x', 'role': 'OPERATOR', 'participantId': pid}));
    final (session, _) = build();
    await session.load();
    expect(session.isLoggedIn, isFalse);
    expect(await db.getSetting(SettingKeys.accessToken), isNull);
  });
}
