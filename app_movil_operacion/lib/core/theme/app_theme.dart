import 'package:flutter/material.dart';

import 'app_colors.dart';

/// Tipografía centralizada (Material 3, tamaños pensados para uso en campo).
abstract final class AppTextStyles {
  static const sectionLabel = TextStyle(fontSize: 12, fontWeight: FontWeight.w800, letterSpacing: 1.2, color: AppColors.darkGreen);
  static const headline = TextStyle(fontSize: 22, fontWeight: FontWeight.w800, color: AppColors.darkGray);
  static const cardTitle = TextStyle(fontSize: 17, fontWeight: FontWeight.w700, color: AppColors.darkGray);
  static const price = TextStyle(fontSize: 17, fontWeight: FontWeight.w800, color: AppColors.green);
  static const body = TextStyle(fontSize: 14, color: AppColors.darkGray);
  static const muted = TextStyle(fontSize: 13, color: AppColors.mediumGray);
}

/// Estilos de botón reutilizables.
abstract final class AppButtonStyles {
  static final primary = FilledButton.styleFrom(
    backgroundColor: AppColors.green,
    foregroundColor: AppColors.white,
    minimumSize: const Size(64, 48),
    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
    textStyle: const TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
  );

  static final secondary = OutlinedButton.styleFrom(
    foregroundColor: AppColors.darkGreen,
    minimumSize: const Size(64, 48),
    side: const BorderSide(color: AppColors.green, width: 1.4),
    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
    textStyle: const TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
  );

  static final danger = OutlinedButton.styleFrom(
    foregroundColor: AppColors.danger,
    minimumSize: const Size(64, 48),
    side: const BorderSide(color: AppColors.danger),
    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
  );
}

/// Decoración de tarjetas.
abstract final class AppCardStyles {
  static const radius = 18.0;

  static BoxDecoration surface({bool highlighted = false}) => BoxDecoration(
        color: AppColors.white,
        borderRadius: BorderRadius.circular(radius),
        border: Border.all(color: highlighted ? AppColors.lime : AppColors.border, width: highlighted ? 1.6 : 1),
        boxShadow: const [BoxShadow(color: Color(0x0F000000), blurRadius: 10, offset: Offset(0, 3))],
      );
}

abstract final class AppTheme {
  static ThemeData light() {
    final scheme = ColorScheme.fromSeed(
      seedColor: AppColors.green,
      primary: AppColors.green,
      onPrimary: AppColors.white,
      secondary: AppColors.lime,
      tertiary: AppColors.darkGreen,
      surface: AppColors.white,
      onSurface: AppColors.darkGray,
      error: AppColors.danger,
    );
    final base = ThemeData(useMaterial3: true, colorScheme: scheme);
    return base.copyWith(
      scaffoldBackgroundColor: AppColors.lightGray,
      appBarTheme: const AppBarTheme(
        backgroundColor: AppColors.lightGray,
        foregroundColor: AppColors.darkGreen,
        elevation: 0,
        scrolledUnderElevation: 0,
        centerTitle: false,
        titleTextStyle: TextStyle(fontSize: 20, fontWeight: FontWeight.w800, color: AppColors.darkGreen),
      ),
      filledButtonTheme: FilledButtonThemeData(style: AppButtonStyles.primary),
      outlinedButtonTheme: OutlinedButtonThemeData(style: AppButtonStyles.secondary),
      textButtonTheme: TextButtonThemeData(style: TextButton.styleFrom(foregroundColor: AppColors.darkGreen)),
      cardTheme: CardThemeData(
        color: AppColors.white,
        elevation: 0,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(AppCardStyles.radius),
          side: const BorderSide(color: AppColors.border),
        ),
      ),
      chipTheme: base.chipTheme.copyWith(
        backgroundColor: AppColors.white,
        selectedColor: AppColors.limeSoft,
        side: const BorderSide(color: AppColors.border),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
        labelStyle: const TextStyle(color: AppColors.darkGray, fontWeight: FontWeight.w600),
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: AppColors.white,
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 14),
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(14), borderSide: const BorderSide(color: AppColors.border)),
        enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(14), borderSide: const BorderSide(color: AppColors.border)),
        focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(14), borderSide: const BorderSide(color: AppColors.green, width: 1.6)),
      ),
      navigationBarTheme: NavigationBarThemeData(
        backgroundColor: AppColors.white,
        indicatorColor: AppColors.limeSoft,
        iconTheme: WidgetStateProperty.resolveWith((s) =>
            IconThemeData(color: s.contains(WidgetState.selected) ? AppColors.darkGreen : AppColors.mediumGray)),
        labelTextStyle: WidgetStateProperty.resolveWith((s) => TextStyle(
              fontSize: 12,
              fontWeight: s.contains(WidgetState.selected) ? FontWeight.w800 : FontWeight.w500,
              color: s.contains(WidgetState.selected) ? AppColors.darkGreen : AppColors.mediumGray,
            )),
      ),
      snackBarTheme: const SnackBarThemeData(behavior: SnackBarBehavior.floating, backgroundColor: AppColors.darkGreen),
      dividerTheme: const DividerThemeData(color: AppColors.border, space: 1),
    );
  }
}
