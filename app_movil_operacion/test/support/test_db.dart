import 'dart:io';

import 'package:agroruta_operacion/core/storage/local_database.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

/// Base SQLite real (FFI) en un archivo temporal, la misma implementación que usa el teléfono.
Future<LocalDatabase> openTestDatabase() async {
  sqfliteFfiInit();
  final dir = await Directory.systemTemp.createTemp('agroruta_test_');
  return LocalDatabase.open(factory: databaseFactoryFfi, path: '${dir.path}${Platform.pathSeparator}test.db');
}
