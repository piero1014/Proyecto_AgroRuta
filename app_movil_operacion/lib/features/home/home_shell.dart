import 'dart:async';

import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../../core/realtime/realtime_service.dart';
import '../../core/util/catalog.dart';
import '../../core/util/formatters.dart';
import '../activity/activity_screen.dart';
import '../map/map_screen.dart';
import '../market/screens/market_screen.dart';
import '../market/screens/negotiation_screen.dart';
import '../profile/profile_screen.dart';

/// Navegación principal: Mercado (inicio) · Mapa · Actividad · Perfil.
/// - Escucha los eventos WebSocket (ADR-046): actualiza el contador de Actividad y muestra avisos breves
///   (SnackBar), nunca diálogos.
/// - Si el tiempo real está desconectado, consulta por REST cada 30 s (respaldo).
class HomeShell extends StatefulWidget {
  const HomeShell({super.key});

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  final _s = AppServices.instance;
  int _index = 0;
  int _pending = 0;
  Timer? _fallback;
  StreamSubscription<RealtimeEvent>? _sub;

  @override
  void initState() {
    super.initState();
    _refreshPending();
    _sub = _s.realtime.events.listen(_onEvent);
    _fallback = Timer.periodic(const Duration(seconds: 30), (_) {
      if (!_s.realtime.isConnected) _refreshPending();
    });
  }

  @override
  void dispose() {
    _sub?.cancel();
    _fallback?.cancel();
    super.dispose();
  }

  String get _me => _s.session.participantId ?? '';

  Future<void> _refreshPending() async {
    final me = _s.session.participantId;
    if (me == null) return;
    try {
      final negs = (await _s.market.listNegotiations(participantId: me)).content;
      final pending = negs.where((n) => n.isMyTurn(me)).length;
      if (mounted && pending != _pending) setState(() => _pending = pending);
    } catch (_) {
      // sin red: se conserva el último valor
    }
  }

  void _onEvent(RealtimeEvent e) {
    if (!mounted) return;
    if (e.isNegotiation || e.isResync) _refreshPending();
    final text = _describe(e);
    if (text == null) return;
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(
        content: Text(text),
        duration: const Duration(seconds: 4),
        action: e.isNegotiation
            ? SnackBarAction(
                label: 'Ver',
                onPressed: () => Navigator.push(context, MaterialPageRoute(builder: (_) => NegotiationScreen(negotiationId: e.entityId!))),
              )
            : null,
      ));
  }

  /// Texto del aviso; null si no corresponde avisar (p. ej. la acción la hizo el propio usuario).
  String? _describe(RealtimeEvent e) {
    final mine = e.actorParticipantId == _me;
    String money() {
      final price = e.numValue('unitPrice');
      if (price == null) return '';
      final basis = e.str('pricingBasis');
      return basis == 'FLAT'
          ? ' ${formatMoney(price, e.str('currency'))}'
          : ' ${formatUnitPrice(price, e.str('currency'), e.str('unit') ?? 'KG')}';
    }

    return switch (e.eventType) {
      'negotiation.created' when !mine => e.str('market') == 'TRANSPORT' ? 'Nueva oferta de transporte:${money()}' : 'Nueva propuesta recibida:${money()}',
      'negotiation.counteroffered' when !mine => 'Contraoferta recibida:${money()}',
      'negotiation.accepted' when !mine => '¡Tu negociación fue aceptada!',
      'negotiation.rejected' when !mine => 'Tu propuesta fue rechazada',
      'negotiation.cancelled' when !mine => 'Una negociación fue cancelada',
      'transport.status.changed' when !mine => 'Transporte actualizado: ${e.str('cargoDescription') ?? ''}',
      'market.listing.created' when !mine && _index != 0 => _opportunity(e),
      _ => null,
    };
  }

  String _opportunity(RealtimeEvent e) {
    final p = e.str('productType');
    final qty = e.numValue('quantity');
    final what = p == null ? (e.str('cargoDescription') ?? 'carga') : '${productInfo(p).emoji} ${productInfo(p).label}';
    return 'Nueva oportunidad: $what ${formatQuantity(qty, e.str('unit'))}';
  }

  void _go(int i) {
    setState(() => _index = i);
    _refreshPending();
  }

  @override
  Widget build(BuildContext context) {
    final body = switch (_index) {
      0 => MarketScreen(key: const PageStorageKey('market'), onOpenActivity: () => _go(2), pendingResponses: _pending),
      1 => const MapScreen(),
      2 => const ActivityScreen(),
      _ => const ProfileScreen(),
    };
    return Scaffold(
      body: body,
      bottomNavigationBar: NavigationBar(
        selectedIndex: _index,
        onDestinationSelected: _go,
        destinations: [
          const NavigationDestination(icon: Icon(Icons.storefront_outlined), selectedIcon: Icon(Icons.storefront), label: 'Mercado'),
          const NavigationDestination(icon: Icon(Icons.map_outlined), selectedIcon: Icon(Icons.map), label: 'Mapa'),
          NavigationDestination(
            icon: Badge(isLabelVisible: _pending > 0, label: Text('$_pending'), child: const Icon(Icons.notifications_none)),
            selectedIcon: Badge(isLabelVisible: _pending > 0, label: Text('$_pending'), child: const Icon(Icons.notifications)),
            label: 'Actividad',
          ),
          const NavigationDestination(icon: Icon(Icons.person_outline), selectedIcon: Icon(Icons.person), label: 'Perfil'),
        ],
      ),
    );
  }
}
