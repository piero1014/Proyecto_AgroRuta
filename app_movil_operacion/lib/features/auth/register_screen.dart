import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../../core/api/api_exception.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_theme.dart';
import '../../core/ui/components.dart';
import '../../core/ui/error_presenter.dart';
import '../profile/profile_form.dart';
import '../profile/profile_models.dart';

/// Registro desde la app (`POST /api/v1/auth/register`, ADR-044): rol → datos → cuenta creada con sesión iniciada.
class RegisterScreen extends StatefulWidget {
  const RegisterScreen({super.key});

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  AppRole? _role;

  @override
  Widget build(BuildContext context) {
    final role = _role;
    return PopScope(
      canPop: role == null,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) setState(() => _role = null);
      },
      child: role == null ? _RolePicker(onPick: (r) => setState(() => _role = r)) : _RegisterForm(role: role),
    );
  }
}

class _RolePicker extends StatelessWidget {
  const _RolePicker({required this.onPick});

  final ValueChanged<AppRole> onPick;

  static const _icons = {
    AppRole.producer: Icons.agriculture,
    AppRole.carrier: Icons.local_shipping,
    AppRole.collector: Icons.storefront,
  };

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Crear cuenta')),
        body: SafeArea(
          child: ListView(padding: const EdgeInsets.all(16), children: [
            const Center(child: AppLogo(size: 96)),
            const SizedBox(height: 8),
            const Text('¿Cómo participarás en AgroRuta?', textAlign: TextAlign.center, style: AppTextStyles.headline),
            const SizedBox(height: 4),
            const Text('Podrás actualizar tus datos luego desde tu perfil.', textAlign: TextAlign.center, style: AppTextStyles.muted),
            const SizedBox(height: 16),
            for (final r in AppRole.values)
              AppCard(
                key: Key('role_${r.code}'),
                margin: const EdgeInsets.symmetric(vertical: 6),
                onTap: () => onPick(r),
                child: Row(children: [
                  Container(
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(color: AppColors.limeSoft, borderRadius: BorderRadius.circular(14)),
                    child: Icon(_icons[r], color: AppColors.darkGreen, size: 30),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                      Text(r.label, style: AppTextStyles.cardTitle),
                      const SizedBox(height: 2),
                      Text(r.tagline, style: AppTextStyles.muted),
                    ]),
                  ),
                  const Icon(Icons.chevron_right, color: AppColors.mediumGray),
                ]),
              ),
          ]),
        ),
      );
}

class _RegisterForm extends StatefulWidget {
  const _RegisterForm({required this.role});

  final AppRole role;

  @override
  State<_RegisterForm> createState() => _RegisterFormState();
}

class _RegisterFormState extends State<_RegisterForm> {
  final _name = TextEditingController();
  final _email = TextEditingController();
  final _password = TextEditingController();
  final _confirm = TextEditingController();
  final _profile = ProfileFormController();
  Map<String, String> _errors = {};
  bool _busy = false;
  bool _obscure = true;

  @override
  void dispose() {
    for (final c in [_name, _email, _password, _confirm]) {
      c.dispose();
    }
    _profile.dispose();
    super.dispose();
  }

  Map<String, String> _validate(ProfileFields fields) {
    final e = <String, String>{};
    if (_name.text.trim().isEmpty) e['displayName'] = 'Escribe tu nombre o razón social';
    if (!emailPattern.hasMatch(_email.text.trim())) e['email'] = 'Correo no válido';
    if (_password.text.length < 8) e['password'] = 'Mínimo 8 caracteres';
    if (_confirm.text != _password.text) e['confirm'] = 'Las contraseñas no coinciden';
    e.addAll(fields.validate(widget.role));
    return e;
  }

  Future<void> _submit() async {
    final fields = _profile.build();
    final errors = _validate(fields);
    setState(() => _errors = errors);
    if (errors.isNotEmpty) {
      showSnack(context, 'Revisa los campos marcados');
      return;
    }
    setState(() => _busy = true);
    try {
      await AppServices.instance.session.register(
        RegisterInput(role: widget.role, displayName: _name.text, email: _email.text, password: _password.text, fields: fields),
      );
      if (mounted) Navigator.of(context).popUntil((r) => r.isFirst); // main.dart ya muestra el mercado
    } on ApiException catch (e) {
      if (e.code == 'EMAIL_TAKEN') {
        setState(() => _errors = {'email': 'Este correo ya tiene una cuenta. Inicia sesión.'});
      } else if (e.details.isNotEmpty) {
        setState(() => _errors = {for (final d in e.details) d.field ?? 'general': d.message});
        if (mounted) showSnack(context, 'El servidor rechazó algunos datos');
      } else if (mounted) {
        await showErrorDialog(context, e);
      }
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final role = widget.role;
    return Scaffold(
      appBar: AppBar(title: Text('Registro · ${role.label}')),
      body: SafeArea(
        child: ListView(padding: const EdgeInsets.fromLTRB(16, 4, 16, 24), children: [
          const Text('TUS DATOS', style: AppTextStyles.sectionLabel),
          const SizedBox(height: 10),
          TextField(
            key: const Key('displayName'),
            controller: _name,
            textCapitalization: TextCapitalization.words,
            decoration: InputDecoration(
              labelText: role == AppRole.producer ? 'Nombre completo o razón social' : 'Nombre o razón social',
              prefixIcon: const Icon(Icons.badge_outlined),
              errorText: _errors['displayName'],
            ),
          ),
          const SizedBox(height: 12),
          TextField(
            key: const Key('email'),
            controller: _email,
            keyboardType: TextInputType.emailAddress,
            autocorrect: false,
            decoration: InputDecoration(labelText: 'Correo electrónico', prefixIcon: const Icon(Icons.mail_outline), errorText: _errors['email']),
          ),
          const SizedBox(height: 12),
          TextField(
            key: const Key('newPassword'),
            controller: _password,
            obscureText: _obscure,
            decoration: InputDecoration(
              labelText: 'Contraseña',
              helperText: 'Mínimo 8 caracteres',
              prefixIcon: const Icon(Icons.lock_outline),
              errorText: _errors['password'],
              suffixIcon: IconButton(
                icon: Icon(_obscure ? Icons.visibility_outlined : Icons.visibility_off_outlined),
                onPressed: () => setState(() => _obscure = !_obscure),
              ),
            ),
          ),
          const SizedBox(height: 12),
          TextField(
            key: const Key('confirmPassword'),
            controller: _confirm,
            obscureText: _obscure,
            decoration: InputDecoration(labelText: 'Confirmar contraseña', prefixIcon: const Icon(Icons.lock_outline), errorText: _errors['confirm']),
          ),
          const SizedBox(height: 12),
          ProfileFieldsForm(controller: _profile, role: role, errors: _errors),
          const SizedBox(height: 8),
          const Text(
            'Foto de perfil: aún no disponible (el servidor no almacena imágenes en esta versión).',
            style: AppTextStyles.muted,
          ),
          const SizedBox(height: 20),
          PrimaryButton(key: const Key('submitRegister'), label: 'Crear cuenta', icon: Icons.check, busy: _busy, onPressed: _submit),
          const SizedBox(height: 8),
          const Text(
            'Tu documento, teléfono y correo son privados: no se muestran a otros usuarios ni en la consulta pública del QR.',
            textAlign: TextAlign.center,
            style: AppTextStyles.muted,
          ),
        ]),
      ),
    );
  }
}
