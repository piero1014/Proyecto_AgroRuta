import 'dart:async';

import 'package:geolocator/geolocator.dart';

/// Lectura de posición del dispositivo, desacoplada de geolocator para poder probar la lógica.
class LocationFix {
  LocationFix({required this.latitude, required this.longitude, required this.capturedAt, this.accuracyMeters, this.speed});

  final double latitude;
  final double longitude;

  /// Instante de la lectura según el dispositivo (se envía como `capturedAt`).
  final DateTime capturedAt;
  final double? accuracyMeters;

  /// m/s, como exige el contrato.
  final double? speed;
}

class LocationPermissionException implements Exception {
  LocationPermissionException(this.message, {this.permanentlyDenied = false, this.serviceDisabled = false});

  final String message;
  final bool permanentlyDenied;
  final bool serviceDisabled;

  @override
  String toString() => message;
}

abstract class LocationSource {
  /// Verifica servicio de ubicación y permiso; lo solicita si hace falta.
  Future<void> ensurePermission();

  /// Lecturas periódicas cada [interval]. En Android se ejecuta como servicio en primer plano con
  /// notificación persistente, para que siga capturando con la pantalla apagada o la app en segundo plano.
  Stream<LocationFix> watch(Duration interval);

  /// Una lectura inmediata.
  Future<LocationFix> current();
}

class GeolocatorLocationSource implements LocationSource {
  @override
  Future<void> ensurePermission() async {
    if (!await Geolocator.isLocationServiceEnabled()) {
      throw LocationPermissionException('El servicio de ubicación (GPS) del teléfono está desactivado.', serviceDisabled: true);
    }
    var perm = await Geolocator.checkPermission();
    if (perm == LocationPermission.denied) {
      perm = await Geolocator.requestPermission();
    }
    if (perm == LocationPermission.deniedForever) {
      throw LocationPermissionException(
          'Permiso de ubicación denegado permanentemente. Habilítalo en Ajustes > Apps > AgroRuta Operación.',
          permanentlyDenied: true);
    }
    if (perm == LocationPermission.denied || perm == LocationPermission.unableToDetermine) {
      throw LocationPermissionException('Se necesita el permiso de ubicación para registrar el recorrido.');
    }
  }

  LocationSettings _settings(Duration interval, {bool foreground = true}) => AndroidSettings(
        accuracy: LocationAccuracy.high,
        distanceFilter: 0,
        intervalDuration: interval,
        foregroundNotificationConfig: foreground
            ? const ForegroundNotificationConfig(
                notificationTitle: 'AgroRuta: transporte en curso',
                notificationText: 'Registrando la ubicación del transporte según el intervalo configurado.',
                notificationChannelName: 'Rastreo de transporte',
                enableWakeLock: true,
                setOngoing: true,
              )
            : null,
      );

  @override
  Stream<LocationFix> watch(Duration interval) =>
      Geolocator.getPositionStream(locationSettings: _settings(interval)).map(_toFix);

  @override
  Future<LocationFix> current() async => _toFix(await Geolocator.getCurrentPosition(
        locationSettings: AndroidSettings(accuracy: LocationAccuracy.high, timeLimit: const Duration(seconds: 60)),
      ));

  static LocationFix _toFix(Position p) => LocationFix(
        latitude: p.latitude,
        longitude: p.longitude,
        capturedAt: p.timestamp.toUtc(),
        accuracyMeters: p.accuracy.isFinite && p.accuracy >= 0 ? p.accuracy : null,
        speed: p.speed.isFinite && p.speed >= 0 && p.speed <= 100 ? p.speed : null,
      );
}
