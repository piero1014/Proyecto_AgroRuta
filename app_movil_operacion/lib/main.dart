import 'package:flutter/material.dart';

import 'app_services.dart';
import 'core/theme/app_theme.dart';
import 'core/ui/components.dart';
import 'features/auth/login_screen.dart';
import 'features/home/home_shell.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // El logo se muestra mientras se abre la base local y se restaura la sesión.
  runApp(const MaterialApp(debugShowCheckedModeBanner: false, home: SplashView()));
  final services = await AppServices.bootstrap();
  runApp(AgroRutaApp(services: services));
}

class AgroRutaApp extends StatelessWidget {
  const AgroRutaApp({super.key, required this.services});

  final AppServices services;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'AgroRuta',
      debugShowCheckedModeBanner: false,
      theme: AppTheme.light(),
      home: ListenableBuilder(
        listenable: services.session,
        // Al iniciar o cerrar sesión cambia la pantalla raíz (KeyedSubtree descarta la pila anterior).
        builder: (context, _) => services.session.isLoggedIn
            ? KeyedSubtree(key: ValueKey(services.session.user!.id), child: const HomeShell())
            : const LoginScreen(),
      ),
    );
  }
}
