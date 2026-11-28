import 'package:flutter/material.dart';

import '../core/public_api.dart';
import 'lot_screen.dart';
import 'scanner_screen.dart';

/// Inicio: escanear el QR del producto o ingresar la URL/código manualmente.
/// Sin autenticación: la consulta pública no la requiere.
class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key, required this.api});

  final PublicTraceabilityApi api;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final _input = TextEditingController();
  String? _error;

  @override
  void dispose() {
    _input.dispose();
    super.dispose();
  }

  void _open(String raw) {
    final token = extractPublicToken(raw);
    if (token == null) {
      setState(() => _error = 'El código no es válido. Escanea el QR del producto o pega la URL completa.');
      return;
    }
    setState(() => _error = null);
    Navigator.of(context).push(MaterialPageRoute(builder: (_) => LotScreen(api: widget.api, token: token)));
  }

  Future<void> _scan() async {
    final value = await Navigator.of(context).push<String>(MaterialPageRoute(builder: (_) => const ScannerScreen()));
    if (value != null && mounted) {
      _input.text = value;
      _open(value);
    }
  }

  Future<void> _settings() async {
    final ctrl = TextEditingController(text: AppConfig.apiBaseUrl);
    final saved = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Servidor'),
        content: TextField(
          key: const Key('serverField'),
          controller: ctrl,
          keyboardType: TextInputType.url,
          decoration: const InputDecoration(labelText: 'URL del backend', helperText: 'Solo para pruebas; no se guarda al cerrar la app.'),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancelar')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Usar')),
        ],
      ),
    );
    if (saved == true) setState(() => AppConfig.apiBaseUrl = ctrl.text);
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Scaffold(
      appBar: AppBar(
        title: const Text('AgroRuta Consulta'),
        actions: [IconButton(tooltip: 'Servidor', icon: const Icon(Icons.settings), onPressed: _settings)],
      ),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(20),
          children: [
            Icon(Icons.qr_code_2, size: 96, color: theme.colorScheme.primary),
            const SizedBox(height: 8),
            Text('Conoce el origen de tu producto', textAlign: TextAlign.center, style: theme.textTheme.titleLarge),
            const SizedBox(height: 8),
            const Text('Escanea el código QR de la etiqueta para ver de dónde viene el lote y su historia.', textAlign: TextAlign.center),
            const SizedBox(height: 24),
            FilledButton.icon(
              key: const Key('scanButton'),
              onPressed: _scan,
              icon: const Icon(Icons.qr_code_scanner),
              label: const Padding(padding: EdgeInsets.symmetric(vertical: 14), child: Text('Escanear QR')),
            ),
            const SizedBox(height: 28),
            Text('¿No puedes escanear? Ingresa la URL o el código', style: theme.textTheme.titleSmall),
            const SizedBox(height: 8),
            TextField(
              key: const Key('codeField'),
              controller: _input,
              keyboardType: TextInputType.url,
              textInputAction: TextInputAction.search,
              onSubmitted: _open,
              decoration: InputDecoration(
                border: const OutlineInputBorder(),
                hintText: 'https://…/lote/…',
                errorText: _error,
                errorMaxLines: 3,
              ),
            ),
            const SizedBox(height: 12),
            OutlinedButton(key: const Key('lookupButton'), onPressed: () => _open(_input.text), child: const Text('Consultar')),
            const SizedBox(height: 24),
            Text('Servidor: ${AppConfig.apiBaseUrl}', textAlign: TextAlign.center, style: theme.textTheme.bodySmall),
          ],
        ),
      ),
    );
  }
}
