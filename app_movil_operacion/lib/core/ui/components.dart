import 'package:flutter/material.dart';

import '../theme/app_colors.dart';
import '../theme/app_theme.dart';
import 'error_presenter.dart';

/// Logo oficial (sin modificar). Se usa en splash, login y registro.
class AppLogo extends StatelessWidget {
  const AppLogo({super.key, this.size = 120});

  final double size;

  @override
  Widget build(BuildContext context) =>
      Image.asset('assets/branding/agroruta_logo.png', width: size, height: size, fit: BoxFit.contain);
}

/// Pantalla mientras se restaura la sesión.
class SplashView extends StatelessWidget {
  const SplashView({super.key});

  @override
  Widget build(BuildContext context) => const Scaffold(
        backgroundColor: AppColors.white,
        body: Center(
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            AppLogo(size: 180),
            SizedBox(height: 12),
            Text('AgroRuta', style: TextStyle(fontSize: 28, fontWeight: FontWeight.w900, color: AppColors.darkGreen)),
            SizedBox(height: 24),
            SizedBox(width: 28, height: 28, child: CircularProgressIndicator(strokeWidth: 3)),
          ]),
        ),
      );
}

enum BadgeTone { positive, active, warning, info, neutral, danger }

/// Insignia de estado: siempre muestra una etiqueta legible (el código del backend va en la lógica, no en la UI).
class StatusBadge extends StatelessWidget {
  const StatusBadge(this.label, {super.key, this.tone = BadgeTone.neutral, this.dot = true});

  final String label;
  final BadgeTone tone;
  final bool dot;

  Color get _color => switch (tone) {
        BadgeTone.positive => AppColors.green,
        BadgeTone.active => AppColors.darkGreen,
        BadgeTone.warning => AppColors.warning,
        BadgeTone.info => AppColors.info,
        BadgeTone.danger => AppColors.danger,
        BadgeTone.neutral => AppColors.mediumGray,
      };

  @override
  Widget build(BuildContext context) {
    final c = _color;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(color: c.withValues(alpha: 0.10), borderRadius: BorderRadius.circular(20)),
      child: Row(mainAxisSize: MainAxisSize.min, children: [
        if (dot) ...[Icon(Icons.circle, size: 8, color: c), const SizedBox(width: 6)],
        Flexible(child: Text(label, overflow: TextOverflow.ellipsis, style: TextStyle(color: c, fontSize: 12, fontWeight: FontWeight.w700))),
      ]),
    );
  }
}

class PrimaryButton extends StatelessWidget {
  const PrimaryButton({super.key, required this.label, this.onPressed, this.icon, this.busy = false, this.expand = true});

  final String label;
  final VoidCallback? onPressed;
  final IconData? icon;
  final bool busy;
  final bool expand;

  @override
  Widget build(BuildContext context) {
    final child = busy
        ? const SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2.5, color: AppColors.white))
        : Row(mainAxisSize: MainAxisSize.min, children: [
            if (icon != null) ...[Icon(icon, size: 20), const SizedBox(width: 8)],
            Flexible(child: Text(label, overflow: TextOverflow.ellipsis)),
          ]);
    final b = FilledButton(onPressed: busy ? null : onPressed, child: child);
    return expand ? SizedBox(width: double.infinity, child: b) : b;
  }
}

class SecondaryButton extends StatelessWidget {
  const SecondaryButton({super.key, required this.label, this.onPressed, this.icon, this.expand = true, this.danger = false});

  final String label;
  final VoidCallback? onPressed;
  final IconData? icon;
  final bool expand;
  final bool danger;

  @override
  Widget build(BuildContext context) {
    final b = OutlinedButton(
      style: danger ? AppButtonStyles.danger : null,
      onPressed: onPressed,
      child: Row(mainAxisSize: MainAxisSize.min, children: [
        if (icon != null) ...[Icon(icon, size: 20), const SizedBox(width: 8)],
        Flexible(child: Text(label, overflow: TextOverflow.ellipsis)),
      ]),
    );
    return expand ? SizedBox(width: double.infinity, child: b) : b;
  }
}

class LoadingState extends StatelessWidget {
  const LoadingState({super.key, this.message});

  final String? message;

  @override
  Widget build(BuildContext context) => Center(
        child: Padding(
          padding: const EdgeInsets.all(32),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            const CircularProgressIndicator(),
            if (message != null) ...[const SizedBox(height: 12), Text(message!, style: AppTextStyles.muted)],
          ]),
        ),
      );
}

class EmptyState extends StatelessWidget {
  const EmptyState({super.key, required this.icon, required this.title, this.message, this.actionLabel, this.onAction});

  final IconData icon;
  final String title;
  final String? message;
  final String? actionLabel;
  final VoidCallback? onAction;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 40),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          Container(
            padding: const EdgeInsets.all(18),
            decoration: const BoxDecoration(color: AppColors.limeSoft, shape: BoxShape.circle),
            child: Icon(icon, size: 36, color: AppColors.darkGreen),
          ),
          const SizedBox(height: 14),
          Text(title, textAlign: TextAlign.center, style: AppTextStyles.cardTitle),
          if (message != null) ...[const SizedBox(height: 6), Text(message!, textAlign: TextAlign.center, style: AppTextStyles.muted)],
          if (actionLabel != null && onAction != null) ...[
            const SizedBox(height: 16),
            PrimaryButton(label: actionLabel!, onPressed: onAction, expand: false, icon: Icons.add),
          ],
        ]),
      );
}

/// Error con reintento. Reutiliza la clasificación de [PresentedError].
class ErrorState extends StatelessWidget {
  const ErrorState({super.key, required this.error, this.onRetry});

  final Object error;
  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) {
    final p = PresentedError.of(error);
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 40),
      child: Column(mainAxisSize: MainAxisSize.min, children: [
        Icon(p.icon, size: 44, color: AppColors.danger),
        const SizedBox(height: 12),
        const Text('No pudimos cargar la información.', textAlign: TextAlign.center, style: AppTextStyles.cardTitle),
        const SizedBox(height: 6),
        Text(p.title, textAlign: TextAlign.center, style: AppTextStyles.muted),
        if (onRetry != null) ...[
          const SizedBox(height: 16),
          SecondaryButton(label: 'Intentar nuevamente', icon: Icons.refresh, onPressed: onRetry, expand: false),
        ],
      ]),
    );
  }
}

/// Encabezado de sección en mayúsculas ("MERCADO") con subtítulo de acción.
class SectionHeader extends StatelessWidget {
  const SectionHeader(this.label, {super.key, this.subtitle, this.trailing});

  final String label;
  final String? subtitle;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 8),
        child: Row(crossAxisAlignment: CrossAxisAlignment.end, children: [
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(label.toUpperCase(), style: AppTextStyles.sectionLabel),
              if (subtitle != null) ...[const SizedBox(height: 4), Text(subtitle!, style: AppTextStyles.headline)],
            ]),
          ),
          ?trailing,
        ]),
      );
}

/// Dato breve con icono (📍 Chorrillos, 📅 28 nov).
class InfoPill extends StatelessWidget {
  const InfoPill(this.icon, this.text, {super.key});

  final IconData icon;
  final String text;

  @override
  Widget build(BuildContext context) => Row(mainAxisSize: MainAxisSize.min, children: [
        Icon(icon, size: 16, color: AppColors.mediumGray),
        const SizedBox(width: 4),
        Flexible(child: Text(text, overflow: TextOverflow.ellipsis, style: AppTextStyles.muted)),
      ]);
}

/// Acción rápida del mercado (chip grande con icono).
class QuickAction extends StatelessWidget {
  const QuickAction({super.key, required this.icon, required this.label, required this.onTap, this.highlighted = false});

  final IconData icon;
  final String label;
  final VoidCallback onTap;
  final bool highlighted;

  @override
  Widget build(BuildContext context) => Material(
        color: highlighted ? AppColors.green : AppColors.white,
        borderRadius: BorderRadius.circular(16),
        child: InkWell(
          borderRadius: BorderRadius.circular(16),
          onTap: onTap,
          child: Container(
            padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(16),
              border: Border.all(color: highlighted ? AppColors.green : AppColors.border),
            ),
            child: Row(mainAxisSize: MainAxisSize.min, children: [
              Icon(icon, size: 20, color: highlighted ? AppColors.white : AppColors.darkGreen),
              const SizedBox(width: 8),
              Text(label, style: TextStyle(fontWeight: FontWeight.w700, color: highlighted ? AppColors.white : AppColors.darkGreen)),
            ]),
          ),
        ),
      );
}

/// Contenedor de tarjeta con toque.
class AppCard extends StatelessWidget {
  const AppCard({super.key, required this.child, this.onTap, this.highlighted = false, this.margin});

  final Widget child;
  final VoidCallback? onTap;
  final bool highlighted;
  final EdgeInsetsGeometry? margin;

  @override
  Widget build(BuildContext context) => Padding(
        padding: margin ?? const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
        child: Material(
          color: Colors.transparent,
          child: InkWell(
            borderRadius: BorderRadius.circular(AppCardStyles.radius),
            onTap: onTap,
            child: Ink(
              decoration: AppCardStyles.surface(highlighted: highlighted),
              child: Padding(padding: const EdgeInsets.all(14), child: child),
            ),
          ),
        ),
      );
}

/// Reputación: el backend aún no la calcula. Se muestra "Sin calificaciones" en lugar de un valor inventado.
class ReputationLabel extends StatelessWidget {
  const ReputationLabel({super.key, this.value});

  final double? value;

  @override
  Widget build(BuildContext context) => Row(mainAxisSize: MainAxisSize.min, children: [
        Icon(Icons.star_rounded, size: 18, color: value == null ? AppColors.border : AppColors.warning),
        const SizedBox(width: 2),
        Text(value == null ? 'Sin calificaciones' : value!.toStringAsFixed(1), style: AppTextStyles.muted),
      ]);
}
