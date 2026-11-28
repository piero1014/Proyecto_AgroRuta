import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../../core/api/api_exception.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_theme.dart';
import '../../core/ui/components.dart';
import '../../core/ui/error_presenter.dart';
import '../../core/util/catalog.dart';
import '../../core/util/formatters.dart';
import '../lots/lot_screens.dart';
import '../market/screens/my_listings_screen.dart';
import '../settings/settings_screen.dart';
import '../transport/screens/transport_list_screen.dart';
import 'profile_form.dart';
import 'profile_models.dart';

/// Perfil propio (`GET /api/v1/profile`). Los datos de contacto son privados: solo los ve su dueño.
class ProfileScreen extends StatefulWidget {
  const ProfileScreen({super.key});

  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {
  final _s = AppServices.instance;
  late Future<Profile> _future = _s.profiles.get();

  Future<void> _reload() async {
    setState(() => _future = _s.profiles.get());
    final p = await _future;
    _s.session.setProfile(p);
  }

  Future<void> _push(Widget w) async {
    final changed = await Navigator.push(context, MaterialPageRoute(builder: (_) => w));
    if (changed == true) _reload();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        body: SafeArea(
          child: RefreshIndicator(
            onRefresh: _reload,
            child: FutureBuilder<Profile>(
              future: _future,
              builder: (context, snap) {
                // Sin servidor no debe quedar atrapado: puede corregir la URL o cerrar sesión desde aquí.
                if (snap.hasError) {
                  return ListView(children: [
                    const SectionHeader('Perfil'),
                    ErrorState(error: snap.error!, onRetry: _reload),
                    Padding(
                      padding: const EdgeInsets.symmetric(horizontal: 16),
                      child: Column(children: [
                        _tile(Icons.settings_outlined, 'Configuración del servidor', () => _push(const SettingsScreen())),
                        _tile(Icons.logout, 'Cerrar sesión', () => confirmLogout(context), danger: true),
                      ]),
                    ),
                  ]);
                }
                if (!snap.hasData) return const LoadingState();
                return _content(snap.data!);
              },
            ),
          ),
        ),
      );

  Widget _content(Profile p) {
    final f = p.fields;
    final role = p.role;
    final initials = p.displayName.trim().split(RegExp(r'\s+')).take(2).map((w) => w.isEmpty ? '' : w[0].toUpperCase()).join();
    return ListView(padding: const EdgeInsets.only(bottom: 24), children: [
      const SectionHeader('Perfil'),
      AppCard(
        child: Row(children: [
          CircleAvatar(
            radius: 32,
            backgroundColor: AppColors.limeSoft,
            child: Text(initials, style: const TextStyle(fontSize: 22, fontWeight: FontWeight.w800, color: AppColors.darkGreen)),
          ),
          const SizedBox(width: 14),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(p.displayName, style: AppTextStyles.headline),
              const SizedBox(height: 4),
              Wrap(spacing: 8, runSpacing: 4, crossAxisAlignment: WrapCrossAlignment.center, children: [
                StatusBadge(role.label, tone: BadgeTone.active, dot: false),
                ReputationLabel(value: p.reputation),
              ]),
            ]),
          ),
        ]),
      ),
      if (f == null)
        AppCard(
          highlighted: true,
          onTap: () => _push(EditProfileScreen(profile: p)),
          child: const Row(children: [
            Icon(Icons.assignment_ind_outlined, color: AppColors.green),
            SizedBox(width: 10),
            Expanded(child: Text('Completa tu perfil: documento, teléfono, ubicación y datos de tu rol.', style: AppTextStyles.body)),
            Icon(Icons.chevron_right),
          ]),
        )
      else ...[
        _section('Información personal', [
          _row(Icons.badge_outlined, '${f.documentType} ${f.documentNumber}'),
          _row(Icons.phone_outlined, f.phone),
          _row(Icons.mail_outline, p.email ?? p.username),
        ]),
        _section('Ubicación', [
          _row(Icons.place_outlined, f.locationDescription),
          if (f.operationZone != null) _row(Icons.map_outlined, (role == AppRole.producer ? 'Zona de producción: ' : 'Zona de operación: ') + f.operationZone!),
          if (f.latitude != null) _row(Icons.my_location, '${f.latitude}, ${f.longitude}'),
          _row(
            f.showOnMap ? Icons.visibility_outlined : Icons.visibility_off_outlined,
            f.showOnMap
                ? 'Visible en el mapa del mercado (ubicación aproximada)'
                : 'No apareces en el mapa (actívalo en Editar información)',
          ),
        ]),
        _section('Información de ${role.label.toLowerCase()}', [
          if (f.businessType != null) _row(Icons.storefront_outlined, f.businessType!),
          if (f.mainProducts.isNotEmpty)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 4),
              child: Wrap(spacing: 6, runSpacing: 6, children: [
                for (final c in f.mainProducts) Chip(label: Text('${productInfo(c).emoji} ${productInfo(c).label}'), visualDensity: VisualDensity.compact),
              ]),
            ),
          if (f.vehicleType != null) _row(Icons.local_shipping_outlined, '${f.vehicleType} · ${formatQuantity(f.vehicleCapacity, f.vehicleCapacityUnit)}'),
          if (f.vehicleDetails != null) _row(Icons.info_outline, f.vehicleDetails!),
          if (f.commercialInfo != null) _row(Icons.notes, f.commercialInfo!),
        ]),
        const Padding(
          padding: EdgeInsets.symmetric(horizontal: 20, vertical: 4),
          child: Text('Tu documento, teléfono y correo no se muestran a otros usuarios.', style: AppTextStyles.muted),
        ),
      ],
      const SizedBox(height: 8),
      Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16),
        child: Column(children: [
          PrimaryButton(key: const Key('editProfile'), label: 'Editar información', icon: Icons.edit_outlined, onPressed: () => _push(EditProfileScreen(profile: p))),
          const SizedBox(height: 10),
          _tile(Icons.inventory_2_outlined, 'Mis publicaciones', () => _push(const MyListingsScreen())),
          if (role != AppRole.carrier) _tile(Icons.qr_code_2, 'Mis lotes y QR', () => _push(const LotsScreen())),
          _tile(Icons.route, role == AppRole.carrier ? 'Mis viajes' : 'Mis transportes', () => _push(const TransportListScreen())),
          _tile(Icons.settings_outlined, 'Configuración', () => _push(const SettingsScreen())),
          _tile(Icons.logout, 'Cerrar sesión', () => confirmLogout(context), danger: true),
        ]),
      ),
    ]);
  }

  Widget _section(String title, List<Widget> children) => AppCard(
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text(title.toUpperCase(), style: AppTextStyles.sectionLabel),
          const SizedBox(height: 8),
          ...children,
        ]),
      );

  Widget _row(IconData icon, String text) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: Row(children: [
          Icon(icon, size: 18, color: AppColors.mediumGray),
          const SizedBox(width: 10),
          Expanded(child: Text(text, style: AppTextStyles.body)),
        ]),
      );

  Widget _tile(IconData icon, String label, VoidCallback onTap, {bool danger = false}) => ListTile(
        contentPadding: const EdgeInsets.symmetric(horizontal: 4),
        leading: Icon(icon, color: danger ? AppColors.danger : AppColors.darkGreen),
        title: Text(label, style: TextStyle(color: danger ? AppColors.danger : AppColors.darkGray, fontWeight: FontWeight.w600)),
        trailing: danger ? null : const Icon(Icons.chevron_right),
        onTap: onTap,
      );
}

/// Editar perfil (`PUT /api/v1/profile`). El rol no cambia; el correo es el usuario de la cuenta.
class EditProfileScreen extends StatefulWidget {
  const EditProfileScreen({super.key, required this.profile});

  final Profile profile;

  @override
  State<EditProfileScreen> createState() => _EditProfileScreenState();
}

class _EditProfileScreenState extends State<EditProfileScreen> {
  late final _name = TextEditingController(text: widget.profile.displayName);
  final _email = TextEditingController();
  late final _form = ProfileFormController(widget.profile.fields);
  Map<String, String> _errors = {};
  bool _busy = false;

  bool get _firstTime => widget.profile.fields == null;

  @override
  void dispose() {
    _name.dispose();
    _email.dispose();
    _form.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    final fields = _form.build();
    final e = fields.validate(widget.profile.role);
    if (_name.text.trim().isEmpty) e['displayName'] = 'Obligatorio';
    if (_firstTime && !emailPattern.hasMatch(_email.text.trim())) e['email'] = 'Correo no válido';
    setState(() => _errors = e);
    if (e.isNotEmpty) return;
    setState(() => _busy = true);
    try {
      final p = await AppServices.instance.profiles.update(displayName: _name.text, email: _firstTime ? _email.text : null, fields: fields);
      AppServices.instance.session.setProfile(p);
      await AppServices.instance.session.refreshParticipant();
      if (!mounted) return;
      showSnack(context, 'Perfil actualizado');
      Navigator.pop(context, true);
    } on ApiException catch (err) {
      if (err.details.isNotEmpty) setState(() => _errors = {for (final d in err.details) d.field ?? 'general': d.message});
      if (err.code == 'EMAIL_TAKEN') setState(() => _errors = {'email': 'Ese correo ya está registrado'});
      if (mounted && err.details.isEmpty) await showErrorDialog(context, err);
    } catch (err) {
      if (mounted) await showErrorDialog(context, err);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Editar información')),
        body: ListView(padding: const EdgeInsets.fromLTRB(16, 4, 16, 24), children: [
          TextField(controller: _name, decoration: InputDecoration(labelText: 'Nombre o razón social', errorText: _errors['displayName'])),
          const SizedBox(height: 12),
          if (_firstTime) ...[
            TextField(
              controller: _email,
              keyboardType: TextInputType.emailAddress,
              decoration: InputDecoration(labelText: 'Correo de contacto', errorText: _errors['email']),
            ),
            const SizedBox(height: 12),
          ] else
            Padding(
              padding: const EdgeInsets.only(bottom: 12),
              child: Text('Correo: ${widget.profile.email} (es tu usuario; no se puede cambiar aquí)', style: AppTextStyles.muted),
            ),
          ProfileFieldsForm(controller: _form, role: widget.profile.role, errors: _errors),
          const SizedBox(height: 20),
          PrimaryButton(label: 'Guardar cambios', icon: Icons.check, busy: _busy, onPressed: _save),
        ]),
      );
}
