/// Configuración centralizada de la app. Es el ÚNICO lugar donde se define la URL del backend.
///
/// Orden de prioridad de la URL base:
/// 1. Valor guardado en el dispositivo desde la pantalla "Configuración" (persistido en SQLite).
/// 2. `--dart-define=API_BASE_URL=...` al compilar/ejecutar.
/// 3. Valor por defecto `http://localhost:8081`.
///
/// Notas para Android:
/// - Emulador: `localhost` es el propio emulador; usar `http://10.0.2.2:8081`.
/// - Teléfono por USB: `adb reverse tcp:8081 tcp:8081` permite usar `http://localhost:8081`.
/// - Teléfono por Wi-Fi: usar la IP LAN del PC, p. ej. `http://192.168.1.50:8081`.
/// - Servidor remoto: su URL HTTPS.
class AppConfig {
  AppConfig._();

  static const String defaultApiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: 'http://localhost:8081',
  );

  /// Prefijo de la API definido en `contracts/api-conventions.md`.
  static const String apiPrefix = '/api/v1';

  /// Tiempo máximo de espera de una petición HTTP.
  static const Duration requestTimeout = Duration(seconds: 15);

  /// Límites del contrato §6.2 / §6.3.
  static const int maxBatchSize = 500;
  static const int minTrackingIntervalMinutes = 10;
  static const int maxTrackingIntervalMinutes = 360;
  static const int defaultTrackingIntervalMinutes = 30;

  /// Reintento periódico de sincronización mientras existan puntos pendientes.
  static const Duration syncRetryInterval = Duration(seconds: 60);

  static String _apiBaseUrl = defaultApiBaseUrl;

  static String get apiBaseUrl => _apiBaseUrl;

  static set apiBaseUrl(String value) {
    _apiBaseUrl = normalizeBaseUrl(value);
  }

  /// Quita espacios y barras finales: `http://h:8081/` -> `http://h:8081`.
  static String normalizeBaseUrl(String value) {
    var v = value.trim();
    while (v.endsWith('/')) {
      v = v.substring(0, v.length - 1);
    }
    return v;
  }

  static bool isValidBaseUrl(String value) {
    final uri = Uri.tryParse(normalizeBaseUrl(value));
    return uri != null && (uri.scheme == 'http' || uri.scheme == 'https') && uri.host.isNotEmpty;
  }
}
