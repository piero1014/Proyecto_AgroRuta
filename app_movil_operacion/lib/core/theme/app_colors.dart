import 'package:flutter/material.dart';

/// Paleta de AgroRuta tomada del logo oficial (`assets/branding/agroruta_logo.png`).
/// Ninguna pantalla debe usar colores sueltos: todo color sale de aquí o del [ColorScheme] del tema.
abstract final class AppColors {
  /// Verde oscuro: marca, navegación, elementos principales.
  static const darkGreen = Color(0xFF0E5A2B);

  /// Verde: botones principales, acciones, elementos activos.
  static const green = Color(0xFF2E8B3A);

  /// Verde lima: destacados, estados positivos, indicadores.
  static const lime = Color(0xFF8CC63F);

  /// Lima muy suave para fondos de chips/insignias positivas.
  static const limeSoft = Color(0xFFEAF5DA);

  static const white = Color(0xFFFFFFFF);

  /// Gris claro: fondos secundarios, separadores, deshabilitados.
  static const lightGray = Color(0xFFF3F5F2);
  static const border = Color(0xFFE1E5DF);

  /// Gris oscuro: texto e información secundaria.
  static const darkGray = Color(0xFF2B2F2B);
  static const mediumGray = Color(0xFF6B716B);

  /// Estados (solo para insignias y mensajes).
  static const warning = Color(0xFFE09A1B);
  static const info = Color(0xFF2F6FAE);
  static const danger = Color(0xFFC62828);
}
