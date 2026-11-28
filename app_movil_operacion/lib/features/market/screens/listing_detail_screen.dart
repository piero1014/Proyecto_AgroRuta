import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/realtime/realtime_widgets.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/ui/components.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/catalog.dart';
import '../../../core/util/formatters.dart';
import '../market_models.dart';
import '../widgets/market_cards.dart';
import '../widgets/proposal_sheet.dart';
import 'negotiation_screen.dart';

class _DetailData<T> {
  _DetailData(this.listing, this.negotiations);

  final T listing;

  /// Negociaciones propias sobre esta publicación (como dueño: todas las recibidas).
  final List<Negotiation> negotiations;
}

Future<void> _openNegotiation(BuildContext context, String id) =>
    Navigator.push(context, MaterialPageRoute(builder: (_) => NegotiationScreen(negotiationId: id)));

Future<bool> _confirmClose(BuildContext context) async =>
    await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Cerrar publicación'),
        content: const Text('Dejará de aparecer en el mercado y se cancelarán las negociaciones abiertas. Los acuerdos ya registrados se mantienen.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Volver')),
          FilledButton(style: FilledButton.styleFrom(backgroundColor: AppColors.danger), onPressed: () => Navigator.pop(ctx, true), child: const Text('Cerrar')),
        ],
      ),
    ) ??
    false;

/// Detalle de un producto (oferta) o necesidad (demanda) con la acción principal según quién mira.
class ProductListingDetailScreen extends StatefulWidget {
  const ProductListingDetailScreen({super.key, required this.listingId, required this.listingType});

  final String listingId;
  final String listingType;

  @override
  State<ProductListingDetailScreen> createState() => _ProductListingDetailScreenState();
}

class _ProductListingDetailScreenState extends State<ProductListingDetailScreen> with RealtimeListener {
  @override
  void initState() {
    super.initState();
    listenRealtime(
      (e) => e.entityId == widget.listingId || (e.isNegotiation && e.str('listingId') == widget.listingId),
      (_) => _reload(),
    );
  }

  final _s = AppServices.instance;
  late Future<_DetailData<ProductListing>> _future = _load();
  bool _busy = false;

  String get _me => _s.session.participantId!;

  Future<_DetailData<ProductListing>> _load() async {
    final l = await _s.market.getProductListing(widget.listingId, widget.listingType);
    final negs = (await _s.market.listNegotiations(participantId: _me, listingId: l.id)).content
      ..sort((a, b) => (b.updatedAt ?? DateTime(0)).compareTo(a.updatedAt ?? DateTime(0)));
    return _DetailData(l, negs);
  }

  void _reload() => setState(() => _future = _load());

  Future<void> _negotiate(ProductListing l) async {
    final capability = l.isOffer
        ? _s.session.firstCapability(['COLLECTOR', 'INTERMEDIARY', 'BUYER'])
        : _s.session.firstCapability(['PRODUCER', 'SELLER', 'COLLECTOR', 'INTERMEDIARY']);
    if (capability == null) {
      showSnack(context, l.isOffer ? 'Tu cuenta no tiene capacidad de compra' : 'Tu cuenta no tiene capacidad de venta');
      return;
    }
    final input = await showProposalSheet(
      context,
      title: l.isOffer ? 'Tu propuesta de compra' : 'Tu oferta para esta necesidad',
      unit: l.unit,
      currency: l.currency ?? 'PEN',
      maxQuantity: l.availableQuantity,
      initialPrice: l.price,
      priceLocked: l.priceMode == 'FIXED',
      suggestedPriceLabel: l.price == null ? null : (l.isOffer ? 'Precio publicado: ' : 'Precio máximo: ') + formatUnitPrice(l.price, l.currency, l.unit),
      submitLabel: l.isOffer ? 'Enviar propuesta' : 'Ofrecer mi producto',
    );
    if (input == null || !mounted) return;
    setState(() => _busy = true);
    try {
      final n = await _s.market.openProductNegotiation(l.id, {
        'participantId': _me,
        'actingCapability': capability,
        'quantity': input.quantity,
        'unit': l.unit,
        'unitPrice': input.unitPrice,
        'currency': l.currency ?? 'PEN',
        'message': input.message,
      });
      if (!mounted) return;
      showSnack(context, 'Propuesta enviada');
      await _openNegotiation(context, n.id);
      _reload();
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _close(ProductListing l) async {
    if (!await _confirmClose(context)) return;
    try {
      await _s.market.closeProductListing(l.id, _me);
      if (mounted) showSnack(context, 'Publicación cerrada');
      _reload();
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: Text(widget.listingType == ListingType.offer ? 'Producto' : 'Necesidad')),
        body: FutureBuilder<_DetailData<ProductListing>>(
          future: _future,
          builder: (context, snap) {
            if (snap.hasError) return ErrorState(error: snap.error!, onRetry: _reload);
            if (!snap.hasData) return const LoadingState();
            final l = snap.data!.listing;
            final negs = snap.data!.negotiations;
            final mine = l.participantId == _me;
            final (statusLabel, tone) = listingStatusView(l.status);
            final p = l.product;
            return RefreshIndicator(
              onRefresh: () async {
                _reload();
                await _future;
              },
              child: ListView(padding: const EdgeInsets.only(bottom: 120), children: [
                AppCard(
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Row(children: [
                      Text(p.emoji, style: const TextStyle(fontSize: 40)),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                          Text(l.isOffer ? 'PRODUCTO' : 'NECESIDAD',
                              style: TextStyle(fontSize: 11, fontWeight: FontWeight.w800, letterSpacing: 1, color: l.isOffer ? AppColors.green : AppColors.info)),
                          Text([p.label, if (l.variety != null) productInfo(l.variety).label].join(' · '), style: AppTextStyles.headline),
                        ]),
                      ),
                      StatusBadge(statusLabel, tone: tone),
                    ]),
                    const SizedBox(height: 14),
                    Text(
                      '${formatQuantity(l.availableQuantity, l.unit)} ${l.isOffer ? 'disponibles' : 'por cubrir'}'
                      '${l.availableQuantity < l.quantity ? ' de ${formatQuantity(l.quantity, l.unit)}' : ''}',
                      style: AppTextStyles.cardTitle,
                    ),
                    const SizedBox(height: 4),
                    Text(
                      l.price == null
                          ? (l.priceMode == 'QUOTE_REQUESTED' ? 'Precio a cotizar' : 'Precio a convenir')
                          : '${l.isOffer ? '' : 'Hasta '}${formatUnitPrice(l.price, l.currency, l.unit)}'
                              '${l.priceMode == 'FIXED' ? ' · fijo' : l.priceMode == 'NEGOTIABLE' ? ' · negociable' : ''}',
                      style: AppTextStyles.price.copyWith(fontSize: 20),
                    ),
                    const Divider(height: 26),
                    InfoPill(Icons.place_outlined, l.locationDescription),
                    const SizedBox(height: 6),
                    if (l.date != null) InfoPill(Icons.event_outlined, (l.isOffer ? 'Disponible desde ' : 'Requerido para el ') + formatShortDate(l.date)),
                    const SizedBox(height: 6),
                    InfoPill(Icons.workspace_premium_outlined, 'Calidad: ${qualityLabel(l.quality)}'),
                    if (l.lotCount > 0) ...[
                      const SizedBox(height: 6),
                      InfoPill(Icons.qr_code_2, '${l.lotCount} lote(s) con trazabilidad QR'),
                    ],
                    if (l.terms != null && l.terms!.isNotEmpty) ...[
                      const Divider(height: 26),
                      Text(l.terms!, style: AppTextStyles.body),
                    ],
                    const Divider(height: 26),
                    Row(children: [
                      Expanded(child: ParticipantName(l.participantId, prefix: '${actingLabel(l.actingCapability)} · ', style: AppTextStyles.body)),
                      const ReputationLabel(),
                    ]),
                  ]),
                ),
                if (negs.isNotEmpty) ...[
                  SectionHeader(mine ? 'Propuestas recibidas' : 'Tus negociaciones'),
                  for (final n in negs)
                    NegotiationCard(
                      negotiation: n,
                      me: _me,
                      title: p.label,
                      emoji: p.emoji,
                      onTap: () async {
                        await _openNegotiation(context, n.id);
                        _reload();
                      },
                    ),
                ] else if (mine)
                  const EmptyState(icon: Icons.forum_outlined, title: 'Aún no recibes propuestas', message: 'Te avisaremos en Actividad cuando alguien negocie.'),
              ]),
            );
          },
        ),
        bottomNavigationBar: FutureBuilder<_DetailData<ProductListing>>(
          future: _future,
          builder: (context, snap) {
            if (!snap.hasData) return const SizedBox.shrink();
            final l = snap.data!.listing;
            final mine = l.participantId == _me;
            final myOpen = snap.data!.negotiations.where((n) => n.isOpen && n.requester.participantId == _me).firstOrNull;
            Widget? action;
            if (mine && l.status != 'CLOSED') {
              action = SecondaryButton(label: 'Cerrar publicación', danger: true, icon: Icons.block, onPressed: () => _close(l));
            } else if (!mine && myOpen != null) {
              action = PrimaryButton(label: 'Ver mi negociación', icon: Icons.forum_outlined, onPressed: () => _openNegotiation(context, myOpen.id).then((_) => _reload()));
            } else if (!mine && l.status == 'ACTIVE') {
              action = PrimaryButton(
                key: const Key('negotiateListing'),
                label: l.isOffer ? (l.priceMode == 'FIXED' ? 'Comprar' : 'Negociar') : 'Ofrecer mi producto',
                icon: l.isOffer ? Icons.shopping_basket_outlined : Icons.sell_outlined,
                busy: _busy,
                onPressed: () => _negotiate(l),
              );
            }
            if (action == null) return const SizedBox.shrink();
            return SafeArea(
              child: Container(
                padding: const EdgeInsets.fromLTRB(16, 10, 16, 10),
                decoration: const BoxDecoration(color: AppColors.white, border: Border(top: BorderSide(color: AppColors.border))),
                child: action,
              ),
            );
          },
        ),
      );
}

/// Detalle de una carga (solicitud de transporte): el transportista oferta su precio; quien la publicó ve las ofertas.
class TransportRequestDetailScreen extends StatefulWidget {
  const TransportRequestDetailScreen({super.key, required this.listingId});

  final String listingId;

  @override
  State<TransportRequestDetailScreen> createState() => _TransportRequestDetailScreenState();
}

class _TransportRequestDetailScreenState extends State<TransportRequestDetailScreen> with RealtimeListener {
  @override
  void initState() {
    super.initState();
    listenRealtime(
      (e) => e.entityId == widget.listingId || (e.isNegotiation && e.str('listingId') == widget.listingId),
      (_) => _reload(),
    );
  }

  final _s = AppServices.instance;
  late Future<_DetailData<TransportListing>> _future = _load();
  bool _busy = false;

  String get _me => _s.session.participantId!;

  Future<_DetailData<TransportListing>> _load() async {
    final l = await _s.market.getTransportRequest(widget.listingId);
    final negs = (await _s.market.listNegotiations(participantId: _me, listingId: l.id)).content
      ..sort((a, b) => (b.updatedAt ?? DateTime(0)).compareTo(a.updatedAt ?? DateTime(0)));
    return _DetailData(l, negs);
  }

  void _reload() => setState(() => _future = _load());

  Future<void> _offer(TransportListing l) async {
    if (!_s.session.has('CARRIER')) {
      showSnack(context, 'Solo un transportista puede ofertar sobre una carga');
      return;
    }
    final vehicle = _s.session.profile?.fields;
    final input = await showProposalSheet(
      context,
      title: 'Tu oferta de transporte',
      unit: l.unit,
      currency: l.currency ?? 'PEN',
      maxQuantity: l.quantity,
      quantityLocked: true,
      initialPrice: l.price,
      transport: true,
      pricingBasis: l.pricingBasis ?? 'FLAT',
      suggestedPriceLabel: [
        l.price == null ? 'Sin precio sugerido: propone el tuyo' : 'Precio sugerido: ${formatMoney(l.price, l.currency)}${l.pricingBasis == 'PER_UNIT' ? '/${unitLabel(l.unit)}' : ' por viaje'}',
        if (vehicle?.vehicleCapacity != null)
          'Tu vehículo: ${vehicle!.vehicleType ?? ''} ${formatQuantity(vehicle.vehicleCapacity, vehicle.vehicleCapacityUnit)}',
      ].join('\n'),
      submitLabel: 'Enviar oferta',
    );
    if (input == null || !mounted) return;
    setState(() => _busy = true);
    try {
      final n = await _s.market.openTransportNegotiation(l.id, {
        'participantId': _me,
        'actingCapability': 'CARRIER',
        'quantity': l.quantity,
        'unit': l.unit,
        'unitPrice': input.unitPrice,
        'pricingBasis': input.pricingBasis ?? 'FLAT',
        'currency': l.currency ?? 'PEN',
        'message': input.message,
      });
      if (!mounted) return;
      showSnack(context, 'Oferta enviada');
      await _openNegotiation(context, n.id);
      _reload();
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _close(TransportListing l) async {
    if (!await _confirmClose(context)) return;
    try {
      await _s.market.closeTransportListing(l.id, _me);
      if (mounted) showSnack(context, 'Solicitud cerrada');
      _reload();
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('Carga')),
        body: FutureBuilder<_DetailData<TransportListing>>(
          future: _future,
          builder: (context, snap) {
            if (snap.hasError) return ErrorState(error: snap.error!, onRetry: _reload);
            if (!snap.hasData) return const LoadingState();
            final l = snap.data!.listing;
            final negs = snap.data!.negotiations;
            final mine = l.participantId == _me;
            return RefreshIndicator(
              onRefresh: () async {
                _reload();
                await _future;
              },
              child: ListView(padding: const EdgeInsets.only(bottom: 120), children: [
                TransportCard(listing: l, showStatus: true),
                AppCard(
                  child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    if (l.refrigeration) const Padding(padding: EdgeInsets.only(bottom: 6), child: InfoPill(Icons.ac_unit, 'Requiere refrigeración')),
                    if (l.specialRequirements != null) Padding(padding: const EdgeInsets.only(bottom: 6), child: InfoPill(Icons.info_outline, l.specialRequirements!)),
                    if (l.relatedCommercialAgreementId != null) const Padding(padding: EdgeInsets.only(bottom: 6), child: InfoPill(Icons.handshake_outlined, 'Vinculada a un acuerdo comercial')),
                    Row(children: [
                      Expanded(child: ParticipantName(l.participantId, prefix: 'Solicita: ', style: AppTextStyles.body)),
                      const ReputationLabel(),
                    ]),
                  ]),
                ),
                if (negs.isNotEmpty) ...[
                  SectionHeader(mine ? 'Ofertas de transportistas' : 'Tu oferta'),
                  for (final n in negs)
                    NegotiationCard(
                      negotiation: n,
                      me: _me,
                      title: l.cargoDescription ?? 'Transporte',
                      emoji: '🚚',
                      onTap: () async {
                        await _openNegotiation(context, n.id);
                        _reload();
                      },
                    ),
                ] else if (mine)
                  const EmptyState(icon: Icons.local_shipping_outlined, title: 'Aún no hay ofertas', message: 'Los transportistas verán tu carga en su mercado.'),
              ]),
            );
          },
        ),
        bottomNavigationBar: FutureBuilder<_DetailData<TransportListing>>(
          future: _future,
          builder: (context, snap) {
            if (!snap.hasData) return const SizedBox.shrink();
            final l = snap.data!.listing;
            final mine = l.participantId == _me;
            final myOpen = snap.data!.negotiations.where((n) => n.isOpen && n.requester.participantId == _me).firstOrNull;
            Widget? action;
            if (mine && l.status == 'ACTIVE') {
              action = SecondaryButton(label: 'Cerrar solicitud', danger: true, icon: Icons.block, onPressed: () => _close(l));
            } else if (!mine && myOpen != null) {
              action = PrimaryButton(label: 'Ver mi oferta', icon: Icons.forum_outlined, onPressed: () => _openNegotiation(context, myOpen.id).then((_) => _reload()));
            } else if (!mine && l.status == 'ACTIVE') {
              action = PrimaryButton(key: const Key('offerTransport'), label: 'Ofertar', icon: Icons.local_offer_outlined, busy: _busy, onPressed: () => _offer(l));
            }
            if (action == null) return const SizedBox.shrink();
            return SafeArea(
              child: Container(
                padding: const EdgeInsets.fromLTRB(16, 10, 16, 10),
                decoration: const BoxDecoration(color: AppColors.white, border: Border(top: BorderSide(color: AppColors.border))),
                child: action,
              ),
            );
          },
        ),
      );
}
