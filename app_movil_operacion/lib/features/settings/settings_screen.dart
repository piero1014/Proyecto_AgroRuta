import 'package:flutter/material.dart';

import '../transport/screens/transport_list_screen.dart' show confirmLogout;

import '../../app_services.dart';
import '../../core/config/app_config.dart';
import '../../core/storage/local_database.dart';
import '../../core/ui/error_presenter.dart';

/// Configuración de la URL del backend (único punto de cambio en tiempo de ejecución).
class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key});

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  final _s = AppServices.instance;
  late final _urlCtrl = TextEditingController(text: AppConfig.apiBaseUrl);
  String? _testResult;
  bool _testing = false;

  Future<void> _save() async {
    final v = _urlCtrl.text;
    if (!AppConfig.isValidBaseUrl(v)) {
      showSnack(context, 'URL inválida: usa http(s)://host:puerto');
      return;
    }
    AppConfig.apiBaseUrl = v;
    await _s.local.setSetting(SettingKeys.apiBaseUrl, AppConfig.apiBaseUrl);
    if (mounted) showSnack(context, 'URL guardada: ${AppConfig.apiBaseUrl}');
    await _test();
    await _s.session.load();
    _s.tracking.syncNow();
  }

  Future<void> _reset() async {
    await _s.local.setSetting(SettingKeys.apiBaseUrl, null);
    AppConfig.apiBaseUrl = AppConfig.defaultApiBaseUrl;
    setState(() => _urlCtrl.text = AppConfig.apiBaseUrl);
  }

  Future<void> _test() async {
    setState(() {
      _testing = true;
      _testResult = null;
    });
    try {
      await _s.api.get('/participants', query: {'size': 1});
      _testResult = 'Conexión correcta con ${AppConfig.apiBaseUrl}';
    } catch (e) {
      final p = PresentedError.of(e);
      _testResult = '${p.title}: ${p.message}';
    } finally {
      if (mounted) setState(() => _testing = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Configuración')),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          TextField(
            controller: _urlCtrl,
            keyboardType: TextInputType.url,
            decoration: const InputDecoration(labelText: 'URL base del backend', border: OutlineInputBorder()),
          ),
          const SizedBox(height: 8),
          const Text(
            'En Android, "localhost" es el propio teléfono:\n'
            '• Emulador: http://10.0.2.2:8081\n'
            '• Teléfono por USB: ejecutar "adb reverse tcp:8081 tcp:8081" y usar http://localhost:8081\n'
            '• Teléfono por Wi-Fi: IP LAN del PC, p. ej. http://192.168.1.50:8081\n'
            '• Servidor remoto: su URL https',
          ),
          const SizedBox(height: 12),
          Wrap(spacing: 8, children: [
            FilledButton(onPressed: _save, child: const Text('Guardar y probar')),
            OutlinedButton(onPressed: _testing ? null : _test, child: const Text('Probar')),
            TextButton(onPressed: _reset, child: Text('Restablecer (${AppConfig.defaultApiBaseUrl})')),
          ]),
          if (_testing) const Padding(padding: EdgeInsets.all(8), child: LinearProgressIndicator()),
          if (_testResult != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(_testResult!)),
          const Divider(height: 32),
          ListenableBuilder(
            listenable: _s.tracking,
            builder: (_, _) => Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text('Puntos GPS pendientes de sincronizar: ${_s.tracking.pendingTotal}'),
              Text('Rastreo activo: ${_s.tracking.activeOperationId ?? 'ninguno'}'),
            ]),
          ),
          const SizedBox(height: 8),
          if (_s.session.isLoggedIn) ...[
            Text('Sesión: ${_s.session.user!.username} · ${_s.session.user!.participantDisplayName ?? ''}'),
            const SizedBox(height: 8),
            OutlinedButton.icon(
              icon: const Icon(Icons.logout),
              label: const Text('Cerrar sesión'),
              onPressed: () => confirmLogout(context),
            ),
          ],
        ],
      ),
    );
  }
}
