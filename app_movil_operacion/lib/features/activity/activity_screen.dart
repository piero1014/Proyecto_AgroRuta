import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../../core/realtime/realtime_widgets.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_theme.dart';
import '../../core/ui/components.dart';
import '../../core/util/catalog.dart';
import '../../core/util/formatters.dart';
import '../market/market_models.dart';
import '../market/screens/create_transport_request_screen.dart';
import '../market/screens/negotiation_screen.dart';
import '../market/widgets/market_cards.dart';
import '../transport/screens/transport_list_screen.dart';
import '../transport/transport_models.dart';

/// Actividad: todo lo que requiere atención, construido con datos persistidos del backend
/// (negociaciones y acuerdos propios). Primero lo que espera tu respuesta.
/// Se recarga sola con los eventos WebSocket privados (negociaciones y transporte).
class ActivityScreen extends StatefulWidget {
  const ActivityScreen({super.key});

  @override
  State<ActivityScreen> createState() => _ActivityScreenState();
}

class _ActivityData {
  _ActivityData(this.negotiations, this.commercial, this.logistics);

  final List<Negotiation> negotiations;
  final List<CommercialAgreement> commercial;
  final List<LogisticsAgreement> logistics;
}

class _ActivityScreenState extends State<ActivityScreen> with RealtimeListener {
  final _s = AppServices.instance;
  late Future<_ActivityData> _future = _load();
  int _filter = 0; // 0 negociaciones · 1 acuerdos · 2 transporte

  String get _me => _s.session.participantId!;

  @override
  void initState() {
    super.initState();
    // Negociaciones, acuerdos y transporte se actualizan solos con los eventos privados (ADR-046).
    listenRealtime((e) => e.isNegotiation || e.isTransport, (_) => _reload());
  }

  Future<_ActivityData> _load() async {
    final negs = (await _s.market.listNegotiations(participantId: _me)).content;
    int rank(Negotiation n) => n.isMyTurn(_me) ? 0 : (n.isOpen ? 1 : 2);
    negs.sort((a, b) {
      final r = rank(a).compareTo(rank(b));
      return r != 0 ? r : (b.updatedAt ?? DateTime(0)).compareTo(a.updatedAt ?? DateTime(0));
    });
    final commercial = (await _s.market.listCommercialAgreements(participantId: _me)).content;
    final logistics = (await _s.transport.listLogisticsAgreements(participantId: _me)).content;
    return _ActivityData(negs, commercial, logistics);
  }

  Future<void> _reload() async {
    setState(() => _future = _load());
    await _future;
  }

  Future<void> _push(Widget w) async {
    await Navigator.push(context, MaterialPageRoute(builder: (_) => w));
    _reload();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: SafeArea(
        child: RefreshIndicator(
          onRefresh: _reload,
          child: FutureBuilder<_ActivityData>(
            future: _future,
            builder: (context, snap) {
              final header = <Widget>[
                const SectionHeader('Actividad', subtitle: 'Lo que requiere tu atención'),
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                  child: Row(children: [
                    for (final (i, label) in [(0, 'Negociaciones'), (1, 'Acuerdos'), (2, 'Transporte')])
                      Padding(
                        padding: const EdgeInsets.only(right: 8),
                        child: ChoiceChip(label: Text(label), selected: _filter == i, onSelected: (_) => setState(() => _filter = i)),
                      ),
                  ]),
                ),
              ];
              if (snap.hasError) return ListView(children: [...header, ErrorState(error: snap.error!, onRetry: _reload)]);
              if (!snap.hasData) return ListView(children: [...header, const LoadingState()]);
              final d = snap.data!;
              return ListView(padding: const EdgeInsets.only(bottom: 24), children: [
                ...header,
                ...switch (_filter) {
                  0 => _negotiations(d.negotiations),
                  1 => _agreements(d.commercial),
                  _ => _transport(d.logistics),
                },
              ]);
            },
          ),
        ),
      ),
    );
  }

  List<Widget> _negotiations(List<Negotiation> list) {
    if (list.isEmpty) {
      return [
        const EmptyState(
          icon: Icons.forum_outlined,
          title: 'Sin negociaciones todavía',
          message: 'Cuando envíes o recibas una propuesta aparecerá aquí.',
        ),
      ];
    }
    return [
      for (final n in list)
        _ResolvedNegotiationCard(n: n, me: _me, onTap: () => _push(NegotiationScreen(negotiationId: n.id))),
    ];
  }

  List<Widget> _agreements(List<CommercialAgreement> list) {
    if (list.isEmpty) {
      return [const EmptyState(icon: Icons.handshake_outlined, title: 'Sin acuerdos comerciales', message: 'Los acuerdos se crean al aceptar una propuesta.')];
    }
    return [
      for (final a in list)
        AppCard(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Row(children: [
              Text(productInfo(a.productType).emoji, style: const TextStyle(fontSize: 26)),
              const SizedBox(width: 10),
              Expanded(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text('${a.seller.participantId == _me ? 'Venta' : 'Compra'} · ${productInfo(a.productType).label}', style: AppTextStyles.cardTitle),
                  ParticipantName(a.seller.participantId == _me ? a.buyer.participantId : a.seller.participantId, prefix: 'Con '),
                ]),
              ),
              StatusBadge(a.status == 'ACTIVE' ? 'Vigente' : 'Cancelado', tone: a.status == 'ACTIVE' ? BadgeTone.positive : BadgeTone.neutral),
            ]),
            const SizedBox(height: 8),
            Text('${formatQuantity(a.quantity, a.unit)} · ${formatUnitPrice(a.unitPrice, a.currency, a.unit)} · Total ${formatMoney(a.totalAmount, a.currency)}',
                style: AppTextStyles.body),
            Text('Acordado ${formatRelative(a.acceptedAt)} · pago fuera de la plataforma', style: AppTextStyles.muted),
            if (a.status == 'ACTIVE') ...[
              const SizedBox(height: 8),
              Align(
                alignment: Alignment.centerRight,
                child: TextButton.icon(
                  icon: const Icon(Icons.local_shipping_outlined),
                  label: const Text('Solicitar transporte'),
                  onPressed: () => _push(CreateTransportRequestScreen(commercialAgreementId: a.id)),
                ),
              ),
            ],
          ]),
        ),
    ];
  }

  List<Widget> _transport(List<LogisticsAgreement> list) => [
        AppCard(
          onTap: () => _push(const TransportListScreen()),
          highlighted: true,
          child: const Row(children: [
            Icon(Icons.route, color: AppColors.darkGreen),
            SizedBox(width: 10),
            Expanded(child: Text('Viajes y operaciones de transporte (GPS, entrega)', style: AppTextStyles.cardTitle)),
            Icon(Icons.chevron_right),
          ]),
        ),
        if (list.isEmpty)
          const EmptyState(icon: Icons.local_shipping_outlined, title: 'Sin acuerdos de transporte')
        else
          for (final a in list)
            AppCard(
              onTap: () => _push(const TransportListScreen()),
              child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Row(children: [
                  const Text('🚚', style: TextStyle(fontSize: 24)),
                  const SizedBox(width: 10),
                  Expanded(child: Text(a.cargoDescription, maxLines: 1, overflow: TextOverflow.ellipsis, style: AppTextStyles.cardTitle)),
                  StatusBadge(a.status == 'ACTIVE' ? 'Vigente' : 'Cancelado', tone: a.status == 'ACTIVE' ? BadgeTone.positive : BadgeTone.neutral),
                ]),
                const SizedBox(height: 6),
                Text('${a.pickupLocationDescription} → ${a.deliveryLocationDescription}', style: AppTextStyles.body),
                Text(
                  '${a.carrier.participantId == _me ? 'Transportas tú' : 'Te transportan'} · ${formatMoney(a.totalAmount, a.currency)}',
                  style: AppTextStyles.muted,
                ),
              ]),
            ),
      ];
}

/// Tarjeta de negociación con el título de la publicación (resuelto por id y en caché).
class _ResolvedNegotiationCard extends StatelessWidget {
  const _ResolvedNegotiationCard({required this.n, required this.me, required this.onTap});

  final Negotiation n;
  final String me;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final market = AppServices.instance.market;
    return FutureBuilder<(String, String)>(
      future: () async {
        try {
          if (n.market == 'PRODUCT') {
            final l = await market.resolveProductListing(n.listingId);
            return ('${l.isOffer ? (l.participantId == me ? 'Venta' : 'Compra') : (l.participantId == me ? 'Tu necesidad' : 'Necesidad')} · ${l.product.label}', l.product.emoji);
          }
          final t = await market.resolveTransportListing(n.listingId);
          return ('Transporte · ${t.cargoDescription ?? 'carga'}', '🚚');
        } catch (_) {
          return (n.market == 'PRODUCT' ? 'Negociación de producto' : 'Negociación de transporte', '🤝');
        }
      }(),
      builder: (_, s) => NegotiationCard(
        negotiation: n,
        me: me,
        title: s.data?.$1 ?? '…',
        emoji: s.data?.$2 ?? '🤝',
        onTap: onTap,
      ),
    );
  }
}
