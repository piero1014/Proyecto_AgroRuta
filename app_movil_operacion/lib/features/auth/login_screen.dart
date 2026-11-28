import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../../core/api/api_exception.dart';
import '../../core/config/app_config.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_theme.dart';
import '../../core/ui/components.dart';
import '../../core/ui/error_presenter.dart';
import '../settings/settings_screen.dart';
import 'auth_api.dart';
import 'register_screen.dart';

/// Inicio de sesión con correo (cuentas auto-registradas, ADR-044) o usuario (cuentas creadas en la web).
class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  final _s = AppServices.instance;
  final _user = TextEditingController();
  final _password = TextEditingController();
  bool _busy = false;
  bool _obscure = true;
  String? _error;

  @override
  void dispose() {
    _user.dispose();
    _password.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_user.text.trim().isEmpty || _password.text.isEmpty) {
      setState(() => _error = 'Ingresa tu correo y tu contraseña');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await _s.session.login(_user.text, _password.text);
      // main.dart muestra el mercado al notificar la sesión.
    } on ApiException catch (e) {
      setState(() => _error = e.code == 'INVALID_CREDENTIALS' ? 'Correo o contraseña incorrectos' : PresentedError.of(e).title);
    } on NotOperatorAccountException catch (e) {
      setState(() => _error = e.toString());
    } on NetworkException {
      setState(() => _error = 'Sin conexión con el servidor. Revisa tu red o la URL en Configuración.');
    } catch (e) {
      setState(() => _error = PresentedError.of(e).message);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.white,
      appBar: AppBar(
        backgroundColor: AppColors.white,
        actions: [
          IconButton(
            tooltip: 'Configuración del servidor',
            icon: const Icon(Icons.settings_outlined),
            onPressed: () async {
              await Navigator.push(context, MaterialPageRoute(builder: (_) => const SettingsScreen()));
              setState(() {});
            },
          ),
        ],
      ),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 460),
            child: ListView(
              shrinkWrap: true,
              padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 8),
              children: [
                const Center(child: AppLogo(size: 150)),
                const SizedBox(height: 4),
                const Text('AgroRuta', textAlign: TextAlign.center, style: TextStyle(fontSize: 30, fontWeight: FontWeight.w900, color: AppColors.darkGreen)),
                const SizedBox(height: 4),
                const Text('Vende, compra y mueve tus productos', textAlign: TextAlign.center, style: AppTextStyles.muted),
                const SizedBox(height: 28),
                TextField(
                  key: const Key('username'),
                  controller: _user,
                  autocorrect: false,
                  keyboardType: TextInputType.emailAddress,
                  textInputAction: TextInputAction.next,
                  decoration: const InputDecoration(labelText: 'Correo', hintText: 'tu@correo.com', prefixIcon: Icon(Icons.mail_outline)),
                ),
                const SizedBox(height: 12),
                TextField(
                  key: const Key('password'),
                  controller: _password,
                  obscureText: _obscure,
                  onSubmitted: (_) => _submit(),
                  decoration: InputDecoration(
                    labelText: 'Contraseña',
                    prefixIcon: const Icon(Icons.lock_outline),
                    suffixIcon: IconButton(
                      tooltip: _obscure ? 'Mostrar' : 'Ocultar',
                      icon: Icon(_obscure ? Icons.visibility_outlined : Icons.visibility_off_outlined),
                      onPressed: () => setState(() => _obscure = !_obscure),
                    ),
                  ),
                ),
                if (_error != null) ...[
                  const SizedBox(height: 12),
                  Container(
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(color: AppColors.danger.withValues(alpha: 0.08), borderRadius: BorderRadius.circular(12)),
                    child: Row(children: [
                      const Icon(Icons.error_outline, color: AppColors.danger, size: 20),
                      const SizedBox(width: 8),
                      Expanded(child: Text(_error!, key: const Key('loginError'), style: const TextStyle(color: AppColors.danger))),
                    ]),
                  ),
                ],
                const SizedBox(height: 20),
                PrimaryButton(key: const Key('loginButton'), label: 'Iniciar sesión', busy: _busy, onPressed: _submit),
                const SizedBox(height: 28),
                const Text('¿No tienes una cuenta?', textAlign: TextAlign.center, style: AppTextStyles.muted),
                const SizedBox(height: 8),
                SecondaryButton(
                  key: const Key('registerButton'),
                  label: 'Crear cuenta',
                  icon: Icons.person_add_alt_1_outlined,
                  onPressed: _busy ? null : () => Navigator.push(context, MaterialPageRoute(builder: (_) => const RegisterScreen())),
                ),
                const SizedBox(height: 24),
                Text('Servidor: ${AppConfig.apiBaseUrl}', textAlign: TextAlign.center, style: const TextStyle(fontSize: 11, color: AppColors.mediumGray)),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
