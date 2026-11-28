import 'dart:async';

import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../theme/app_colors.dart';
import 'realtime_service.dart';

/// Punto de estado de la conexión en tiempo real (verde: en vivo; ámbar: reconectando; gris: sin conexión).
class RealtimeIndicator extends StatelessWidget {
  const RealtimeIndicator({super.key});

  @override
  Widget build(BuildContext context) {
    final rt = AppServices.instance.realtime;
    return ListenableBuilder(
      listenable: rt,
      builder: (_, _) {
        final (color, label) = switch (rt.state) {
          RealtimeState.connected => (AppColors.green, 'En vivo'),
          RealtimeState.connecting || RealtimeState.reconnecting => (AppColors.warning, 'Reconectando'),
          RealtimeState.disconnected => (AppColors.mediumGray, 'Sin tiempo real'),
        };
        return Tooltip(
          message: rt.lastError == null ? label : '$label: ${rt.lastError}',
          child: Row(mainAxisSize: MainAxisSize.min, children: [
            Icon(Icons.circle, size: 9, color: color),
            const SizedBox(width: 4),
            Text(label, style: TextStyle(fontSize: 11, color: color, fontWeight: FontWeight.w700)),
          ]),
        );
      },
    );
  }
}

/// Utilidad para pantallas: ejecuta [onEvent] con cada evento que cumpla [where] mientras el widget vive.
mixin RealtimeListener<T extends StatefulWidget> on State<T> {
  StreamSubscription<RealtimeEvent>? _rtSub;

  void listenRealtime(bool Function(RealtimeEvent e) where, void Function(RealtimeEvent e) onEvent) {
    _rtSub?.cancel();
    _rtSub = AppServices.instance.realtime.events.where((e) => e.isResync || where(e)).listen((e) {
      if (mounted) onEvent(e);
    });
  }

  @override
  void dispose() {
    _rtSub?.cancel();
    super.dispose();
  }
}
