/// Errores de la API según `contracts/api-conventions.md`:
/// `{ timestamp, status, code, message, details: [{field, message}], path }`.
library;

class FieldErrorDetail {
  const FieldErrorDetail({this.field, required this.message});

  final String? field;
  final String message;

  factory FieldErrorDetail.fromJson(Map<String, dynamic> json) => FieldErrorDetail(
        field: json['field'] as String?,
        message: (json['message'] ?? '').toString(),
      );

  @override
  String toString() => field == null ? message : '$field: $message';
}

/// Categorías de error que la interfaz distingue (no se convierten todos en un mensaje genérico).
enum ErrorKind {
  /// Sin conexión, tiempo agotado o servidor inalcanzable. La información local se conserva.
  network,

  /// Acción no permitida en el estado actual (p. ej. `INVALID_TRANSPORT_TRANSITION`).
  invalidState,

  /// Cantidad insuficiente (`INSUFFICIENT_AVAILABLE_QUANTITY`).
  insufficientQuantity,

  /// Conflicto de concurrencia (`CONCURRENT_MODIFICATION`, `DATA_INTEGRITY_CONFLICT`).
  concurrency,

  /// Recurso duplicado (`TRANSPORT_OPERATION_ALREADY_EXISTS`).
  duplicate,

  /// Datos inválidos (`VALIDATION_ERROR`, `MALFORMED_REQUEST`).
  validation,

  /// El participante no puede ejecutar la acción (403).
  forbidden,

  /// Sin sesión válida o credenciales incorrectas (401).
  unauthorized,

  /// Recurso inexistente (404).
  notFound,

  /// Error del servidor u otro no clasificado.
  server,
}

/// Error HTTP con cuerpo `ApiError` (o sin él) devuelto por el backend.
class ApiException implements Exception {
  ApiException({
    required this.statusCode,
    required this.code,
    required this.message,
    this.details = const [],
    this.path,
  });

  final int statusCode;
  final String code;
  final String message;
  final List<FieldErrorDetail> details;
  final String? path;

  factory ApiException.fromBody(int statusCode, Object? body) {
    if (body is Map<String, dynamic>) {
      final rawDetails = body['details'];
      return ApiException(
        statusCode: (body['status'] as num?)?.toInt() ?? statusCode,
        code: (body['code'] as String?) ?? 'HTTP_$statusCode',
        message: (body['message'] as String?) ?? 'Error HTTP $statusCode',
        details: rawDetails is List
            ? rawDetails.whereType<Map<String, dynamic>>().map(FieldErrorDetail.fromJson).toList()
            : const [],
        path: body['path'] as String?,
      );
    }
    return ApiException(statusCode: statusCode, code: 'HTTP_$statusCode', message: 'Error HTTP $statusCode');
  }

  ErrorKind get kind {
    switch (code) {
      case 'INVALID_TRANSPORT_TRANSITION':
      case 'TRACKING_NOT_ACTIVE':
      case 'OBSERVATIONS_NOT_ACTIVE':
      case 'AGREEMENT_NOT_ACTIVE':
      case 'TRANSPORT_ALREADY_STARTED':
      case 'PARTICIPANT_NOT_ACTIVE':
        return ErrorKind.invalidState;
      case 'INSUFFICIENT_AVAILABLE_QUANTITY':
        return ErrorKind.insufficientQuantity;
      case 'CONCURRENT_MODIFICATION':
      case 'DATA_INTEGRITY_CONFLICT':
        return ErrorKind.concurrency;
      case 'TRANSPORT_OPERATION_ALREADY_EXISTS':
        return ErrorKind.duplicate;
      case 'VALIDATION_ERROR':
      case 'MALFORMED_REQUEST':
        return ErrorKind.validation;
    }
    if (statusCode == 400) return ErrorKind.validation;
    if (statusCode == 401) return ErrorKind.unauthorized;
    if (statusCode == 403) return ErrorKind.forbidden;
    if (statusCode == 404) return ErrorKind.notFound;
    if (statusCode == 409) return ErrorKind.invalidState;
    return ErrorKind.server;
  }

  /// Mensaje del backend para un campo concreto (para marcar el campo en el formulario).
  String? messageFor(String field) {
    for (final d in details) {
      if (d.field == field || (d.field != null && d.field!.startsWith('$field.'))) return d.message;
    }
    return null;
  }

  @override
  String toString() => 'ApiException($statusCode $code: $message ${details.join('; ')})';
}

/// El servidor no respondió: sin red, DNS, conexión rechazada o tiempo agotado.
class NetworkException implements Exception {
  NetworkException(this.cause);

  final Object cause;

  ErrorKind get kind => ErrorKind.network;

  @override
  String toString() => 'NetworkException($cause)';
}
