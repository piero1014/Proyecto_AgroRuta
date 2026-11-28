import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/ui/components.dart';
import '../../../core/realtime/realtime_widgets.dart';
import '../../../core/util/catalog.dart';
import '../../../core/util/formatters.dart';
import '../../profile/profile_models.dart';
import '../../transport/screens/transport_list_screen.dart';
import '../market_models.dart';
import '../widgets/market_cards.dart';
import 'create_need_screen.dart';
import 'create_offer_screen.dart';
import 'create_transport_request_screen.dart';
import 'listing_detail_screen.dart';
import 'my_listings_screen.dart';

/// Mercado: la pantalla inicial. Muestra oportunidades accionables según el rol, nunca un saludo.
/// - Productor: necesidades de compra (¿quién necesita mis productos?).
/// - Acopiador: productos en venta (¿dónde está lo que necesito?).
/// - Transportista: cargas que necesitan transporte (¿qué puedo transportar?).
class MarketScreen extends StatefulWidget {
  const MarketScreen({super.key, required this.onOpenActivity, this.pendingResponses = 0});

  final VoidCallback onOpenActivity;
  final int pendingResponses;

  @override
  State<MarketScreen> createState() => _MarketScreenState();
}

class _MarketScreenState extends State<MarketScreen> with RealtimeListener {
  /// Oportunidades llegadas en vivo desde la última recarga (se resaltan en un banner).
  final List<String> _live = [];

  @override
  void initState() {
    super.initState();
    // Mercado en tiempo real (ADR-046): nueva publicación relevante → aviso + lista actualizada sin recargar a mano.
    listenRealtime((e) => e.isMarket, (e) {
      if (e.eventType == 'market.listing.created' && e.actorParticipantId != _me) {
        final p = e.str('productType');
        final what = p == null
            ? '🚚 ${e.str('cargoDescription') ?? 'Carga'}'
            : '${productInfo(p).emoji} ${productInfo(p).label}';
        final where = e.str('locationDescription') ?? e.str('originDescription');
        setState(() => _live.insert(0, [what, formatQuantity(e.numValue('quantity'), e.str('unit')), ?where].join(' · ')));
      }
      _reload(keepLive: e.eventType == 'market.listing.created');
    });
  }

  final _s = AppServices.instance;
  final _search = TextEditingController();
  String? _productFilter;
  late Future<List<Object>> _future = _load();

  AppRole get _role => _s.session.role;
  String get _me => _s.session.participantId!;

  @override
  void dispose() {
    _search.dispose();
    super.dispose();
  }

  Future<List<Object>> _load() async {
    final location = _search.text.trim().isEmpty ? null : _search.text.trim();
    switch (_role) {
      case AppRole.carrier:
        final page = await _s.market.searchTransport(listingType: ListingType.transportRequest, location: location);
        return page.content.where((l) => l.participantId != _me).toList();
      case AppRole.producer:
        final page = await _s.market.searchProducts(listingType: ListingType.purchaseRequest, productType: _productFilter, location: location);
        return page.content.where((l) => l.participantId != _me).toList();
      case AppRole.collector:
        final page = await _s.market.searchProducts(listingType: ListingType.offer, productType: _productFilter, location: location);
        return page.content.where((l) => l.participantId != _me).toList();
    }
  }

  Future<void> _reload({bool keepLive = false}) async {
    setState(() {
      if (!keepLive) _live.clear();
      _future = _load();
    });
    await _future;
  }

  Future<void> _push(Widget screen) async {
    final changed = await Navigator.push(context, MaterialPageRoute(builder: (_) => screen));
    if (changed == true || mounted) _reload();
  }

  (String, String) get _headline => switch (_role) {
        AppRole.producer => ('Mercado', 'Oportunidades para tus productos'),
        AppRole.collector => ('Mercado', 'Productos disponibles'),
        AppRole.carrier => ('Cargas', 'Cargas disponibles'),
      };

  List<Widget> _quickActions() => switch (_role) {
        AppRole.producer => [
            QuickAction(key: const Key('qaNewProduct'), icon: Icons.add, label: 'Producto', highlighted: true, onTap: () => _push(const CreateOfferScreen())),
            QuickAction(icon: Icons.inventory_2_outlined, label: 'Mis productos', onTap: () => _push(const MyListingsScreen())),
            QuickAction(icon: Icons.forum_outlined, label: 'Negociaciones', onTap: widget.onOpenActivity),
            QuickAction(icon: Icons.local_shipping_outlined, label: 'Solicitar transporte', onTap: () => _push(const CreateTransportRequestScreen())),
          ],
        AppRole.collector => [
            QuickAction(key: const Key('qaNewNeed'), icon: Icons.add, label: 'Necesidad', highlighted: true, onTap: () => _push(const CreateNeedScreen())),
            QuickAction(icon: Icons.assignment_outlined, label: 'Mis necesidades', onTap: () => _push(const MyListingsScreen())),
            QuickAction(icon: Icons.forum_outlined, label: 'Negociaciones', onTap: widget.onOpenActivity),
            QuickAction(icon: Icons.local_shipping_outlined, label: 'Solicitar transporte', onTap: () => _push(const CreateTransportRequestScreen())),
          ],
        AppRole.carrier => [
            QuickAction(key: const Key('qaTrips'), icon: Icons.route, label: 'Mis viajes', highlighted: true, onTap: () => _push(const TransportListScreen())),
            QuickAction(icon: Icons.local_offer_outlined, label: 'Mis ofertas', onTap: widget.onOpenActivity),
          ],
      };

  @override
  Widget build(BuildContext context) {
    final (label, title) = _headline;
    return Scaffold(
      body: SafeArea(
        child: RefreshIndicator(
          onRefresh: _reload,
          child: CustomScrollView(slivers: [
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
                child: Row(children: [
                  const AppLogo(size: 34),
                  const SizedBox(width: 8),
                  const Text('AgroRuta', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w900, color: AppColors.darkGreen)),
                  const Spacer(),
                  const RealtimeIndicator(),
                  const SizedBox(width: 8),
                  StatusBadge(_role.label, tone: BadgeTone.active, dot: false),
                ]),
              ),
            ),
            SliverToBoxAdapter(child: SectionHeader(label, subtitle: title)),
            if (_live.isNotEmpty)
              SliverToBoxAdapter(
                child: AppCard(
                  key: const Key('liveOpportunities'),
                  highlighted: true,
                  onTap: () => setState(_live.clear),
                  child: Row(children: [
                    const Icon(Icons.bolt, color: AppColors.green),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                        Text(_live.length == 1 ? 'Nueva oportunidad' : '${_live.length} nuevas oportunidades',
                            style: AppTextStyles.cardTitle.copyWith(color: AppColors.darkGreen)),
                        for (final l in _live.take(3)) Text(l, maxLines: 1, overflow: TextOverflow.ellipsis, style: AppTextStyles.body),
                      ]),
                    ),
                    const Icon(Icons.close, size: 18, color: AppColors.mediumGray),
                  ]),
                ),
              ),
            if (widget.pendingResponses > 0)
              SliverToBoxAdapter(
                child: AppCard(
                  highlighted: true,
                  onTap: widget.onOpenActivity,
                  child: Row(children: [
                    const Icon(Icons.notifications_active_outlined, color: AppColors.green),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Text(
                        widget.pendingResponses == 1 ? 'Tienes 1 propuesta esperando tu respuesta' : 'Tienes ${widget.pendingResponses} propuestas esperando tu respuesta',
                        style: AppTextStyles.body.copyWith(fontWeight: FontWeight.w700),
                      ),
                    ),
                    const Icon(Icons.chevron_right),
                  ]),
                ),
              ),
            SliverToBoxAdapter(
              child: SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 8),
                child: Row(children: [for (final a in _quickActions()) Padding(padding: const EdgeInsets.only(right: 8), child: a)]),
              ),
            ),
            SliverToBoxAdapter(
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 4, 16, 4),
                child: TextField(
                  controller: _search,
                  textInputAction: TextInputAction.search,
                  onSubmitted: (_) => _reload(),
                  decoration: InputDecoration(
                    hintText: 'Buscar por ubicación (p. ej. Chorrillos)',
                    prefixIcon: const Icon(Icons.search),
                    suffixIcon: _search.text.isEmpty
                        ? null
                        : IconButton(
                            icon: const Icon(Icons.close),
                            onPressed: () {
                              _search.clear();
                              _reload();
                            },
                          ),
                  ),
                ),
              ),
            ),
            if (_role != AppRole.carrier)
              SliverToBoxAdapter(
                child: SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 4),
                  child: Row(children: [
                    Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: ChoiceChip(label: const Text('Todos'), selected: _productFilter == null, onSelected: (_) {
                        _productFilter = null;
                        _reload();
                      }),
                    ),
                    for (final p in _preferredProducts())
                      Padding(
                        padding: const EdgeInsets.only(right: 6),
                        child: ChoiceChip(
                          label: Text('${p.emoji} ${p.label}'),
                          selected: _productFilter == p.code,
                          onSelected: (_) {
                            _productFilter = _productFilter == p.code ? null : p.code;
                            _reload();
                          },
                        ),
                      ),
                  ]),
                ),
              ),
            FutureBuilder<List<Object>>(
              future: _future,
              builder: (context, snap) {
                if (snap.hasError) return SliverToBoxAdapter(child: ErrorState(error: snap.error!, onRetry: _reload));
                if (!snap.hasData) return const SliverToBoxAdapter(child: LoadingState());
                final items = snap.data!;
                if (items.isEmpty) return SliverToBoxAdapter(child: _empty());
                return SliverPadding(
                  padding: const EdgeInsets.only(top: 4, bottom: 24),
                  sliver: SliverList.builder(itemCount: items.length, itemBuilder: (_, i) => _card(items[i])),
                );
              },
            ),
          ]),
        ),
      ),
    );
  }

  /// Primero los productos del perfil del usuario; luego el resto del catálogo.
  List<ProductInfo> _preferredProducts() {
    final mine = _s.session.profile?.fields?.mainProducts ?? const <String>[];
    return [
      for (final c in mine) productInfo(c),
      for (final p in productCatalog)
        if (!mine.contains(p.code)) p,
    ];
  }

  Widget _card(Object item) {
    if (item is TransportListing) {
      return TransportCard(
        listing: item,
        onTap: () => _push(TransportRequestDetailScreen(listingId: item.id)),
      );
    }
    final l = item as ProductListing;
    void open() => _push(ProductListingDetailScreen(listingId: l.id, listingType: l.listingType));
    return l.isOffer ? ProductCard(listing: l, onTap: open, actionLabel: 'Ver') : NeedCard(listing: l, onTap: open);
  }

  Widget _empty() => switch (_role) {
        AppRole.producer => EmptyState(
            icon: Icons.search_off,
            title: 'No hay necesidades publicadas${_productFilter == null ? '' : ' de ${productInfo(_productFilter).label}'}',
            message: 'Publica tu producto para que los acopiadores te encuentren.',
            actionLabel: 'Publicar producto',
            onAction: () => _push(const CreateOfferScreen()),
          ),
        AppRole.collector => EmptyState(
            icon: Icons.search_off,
            title: 'No hay productos publicados${_productFilter == null ? '' : ' de ${productInfo(_productFilter).label}'}',
            message: 'Publica lo que necesitas y los productores te harán ofertas.',
            actionLabel: 'Publicar necesidad',
            onAction: () => _push(const CreateNeedScreen()),
          ),
        AppRole.carrier => const EmptyState(
            icon: Icons.local_shipping_outlined,
            title: 'No hay cargas disponibles',
            message: 'Desliza hacia abajo para actualizar.',
          ),
      };
}
