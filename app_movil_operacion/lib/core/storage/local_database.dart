import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

/// Base SQLite local del dispositivo. Guarda:
/// - `settings`: URL del backend, participante activo, sesión de rastreo activa, id del dispositivo.
/// - `tracking_points`: cola persistente de puntos GPS (pendientes, sincronizados, rechazados).
///
/// Ningún dato se borra antes de que el backend responda (ver `TrackingSyncService`).
class LocalDatabase {
  LocalDatabase._(this.db);

  final Database db;

  static const int schemaVersion = 1;

  /// Abre (o crea) la base. [factory] y [path] permiten usar `sqflite_common_ffi` en pruebas.
  static Future<LocalDatabase> open({DatabaseFactory? factory, String? path}) async {
    final f = factory ?? databaseFactory;
    final dbPath = path ?? p.join(await f.getDatabasesPath(), 'agroruta_operacion.db');
    final db = await f.openDatabase(
      dbPath,
      options: OpenDatabaseOptions(version: schemaVersion, onCreate: _create),
    );
    return LocalDatabase._(db);
  }

  static Future<void> _create(Database db, int version) async {
    await db.execute('CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT)');
    await db.execute('''
      CREATE TABLE tracking_points (
        client_point_id TEXT PRIMARY KEY,
        operation_id TEXT NOT NULL,
        latitude REAL NOT NULL,
        longitude REAL NOT NULL,
        captured_at TEXT NOT NULL,
        gps_accuracy_meters REAL,
        speed REAL,
        source TEXT NOT NULL,
        device_reference TEXT,
        status TEXT NOT NULL,
        attempts INTEGER NOT NULL DEFAULT 0,
        last_error TEXT,
        created_at TEXT NOT NULL,
        synced_at TEXT
      )''');
    await db.execute('CREATE INDEX ix_tracking_points_op_status ON tracking_points (operation_id, status, captured_at)');
  }

  Future<String?> getSetting(String key) async {
    final rows = await db.query('settings', where: 'key = ?', whereArgs: [key], limit: 1);
    return rows.isEmpty ? null : rows.first['value'] as String?;
  }

  Future<void> setSetting(String key, String? value) async {
    if (value == null) {
      await db.delete('settings', where: 'key = ?', whereArgs: [key]);
    } else {
      await db.insert('settings', {'key': key, 'value': value}, conflictAlgorithm: ConflictAlgorithm.replace);
    }
  }

  Future<void> close() => db.close();
}

/// Claves de `settings`.
class SettingKeys {
  SettingKeys._();
  static const apiBaseUrl = 'apiBaseUrl';
  static const participantId = 'participantId';
  static const deviceReference = 'deviceReference';
  static const activeTrackingOperationId = 'activeTrackingOperationId';
  static const activeTrackingIntervalMinutes = 'activeTrackingIntervalMinutes';
  static const activeTrackingStartedAt = 'activeTrackingStartedAt';
  static const accessToken = 'accessToken';
  static const accessTokenExpiresAt = 'accessTokenExpiresAt';
  static const authUser = 'authUser';
}
