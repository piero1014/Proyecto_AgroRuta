import 'package:flutter/material.dart';

import 'core/public_api.dart';
import 'screens/home_screen.dart';

void main() {
  runApp(ConsultaApp(api: PublicTraceabilityApi()));
}

class ConsultaApp extends StatelessWidget {
  const ConsultaApp({super.key, required this.api});

  final PublicTraceabilityApi api;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'AgroRuta Consulta',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(colorSchemeSeed: const Color(0xFF2F6B3A), useMaterial3: true),
      home: HomeScreen(api: api),
    );
  }
}
