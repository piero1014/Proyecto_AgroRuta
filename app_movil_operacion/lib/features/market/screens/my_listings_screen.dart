import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/ui/components.dart';
import '../../profile/profile_models.dart';
import '../market_models.dart';
import '../widgets/market_cards.dart';
import 'create_need_screen.dart';
import 'create_offer_screen.dart';
import 'create_transport_request_screen.dart';
import 'listing_detail_screen.dart';

/// Mis publicaciones: productos (ofertas), necesidades (demandas) y solicitudes de transporte propias,
/// en todos sus estados (`status` sin filtro). Las pestañas dependen de las capacidades del participante.
class MyListingsScreen extends StatefulWidget {
  const MyListingsScreen({super.key});

  @override
  State<MyListingsScreen> createState() => _MyListingsScreenState();
}

enum _Kind { products, needs, transport }

class _MyListingsScreenState extends State<MyListingsScreen> {
  final _s = AppServices.instance;

  List<_Kind> get _kinds {
    final sells = _s.session.firstCapability(['PRODUCER', 'SELLER', 'COLLECTOR', 'INTERMEDIARY']) != null;
    final buys = _s.session.firstCapability(['COLLECTOR', 'INTERMEDIARY', 'BUYER']) != null;
    final kinds = [if (sells) _Kind.products, if (buys) _Kind.needs, _Kind.transport];
    // El acopiador ve primero sus necesidades.
    if (_s.session.role == AppRole.collector && buys) {
      kinds
        ..remove(_Kind.needs)
        ..insert(0, _Kind.needs);
    }
    return kinds;
  }

  @override
  Widget build(BuildContext context) {
    final kinds = _kinds;
    return DefaultTabController(
      length: kinds.length,
      child: Scaffold(
        appBar: AppBar(
          title: const Text('Mis publicaciones'),
          bottom: TabBar(tabs: [
            for (final k in kinds)
              Tab(text: switch (k) { _Kind.products => 'Productos', _Kind.needs => 'Necesidades', _Kind.transport => 'Transporte' }),
          ]),
        ),
        body: TabBarView(children: [for (final k in kinds) _MyList(kind: k)]),
      ),
    );
  }
}

class _MyList extends StatefulWidget {
  const _MyList({required this.kind});

  final _Kind kind;

  @override
  State<_MyList> createState() => _MyListState();
}

class _MyListState extends State<_MyList> with AutomaticKeepAliveClientMixin {
  final _s = AppServices.instance;
  late Future<List<Object>> _future = _load();

  @override
  bool get wantKeepAlive => true;

  Future<List<Object>> _load() async {
    final me = _s.session.participantId!;
    return switch (widget.kind) {
      _Kind.products => (await _s.market.searchProducts(listingType: ListingType.offer, participantId: me, status: null)).content,
      _Kind.needs => (await _s.market.searchProducts(listingType: ListingType.purchaseRequest, participantId: me, status: null)).content,
      _Kind.transport => (await _s.market.searchTransport(listingType: ListingType.transportRequest, participantId: me, status: null)).content,
    };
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
    super.build(context);
    return RefreshIndicator(
      onRefresh: _reload,
      child: FutureBuilder<List<Object>>(
        future: _future,
        builder: (context, snap) {
          if (snap.hasError) return ListView(children: [ErrorState(error: snap.error!, onRetry: _reload)]);
          if (!snap.hasData) return const LoadingState();
          final items = snap.data!;
          if (items.isEmpty) {
            return ListView(children: [
              switch (widget.kind) {
                _Kind.products => EmptyState(
                    icon: Icons.inventory_2_outlined,
                    title: 'No tienes productos publicados.',
                    actionLabel: 'Crear producto',
                    onAction: () => _push(const CreateOfferScreen()),
                  ),
                _Kind.needs => EmptyState(
                    icon: Icons.assignment_outlined,
                    title: 'No tienes necesidades publicadas.',
                    actionLabel: 'Publicar necesidad',
                    onAction: () => _push(const CreateNeedScreen()),
                  ),
                _Kind.transport => EmptyState(
                    icon: Icons.local_shipping_outlined,
                    title: 'No has solicitado transporte.',
                    actionLabel: 'Solicitar transporte',
                    onAction: () => _push(const CreateTransportRequestScreen()),
                  ),
              },
            ]);
          }
          return ListView.builder(
            padding: const EdgeInsets.symmetric(vertical: 8),
            itemCount: items.length,
            itemBuilder: (_, i) {
              final it = items[i];
              if (it is TransportListing) {
                return TransportCard(listing: it, showStatus: true, onTap: () => _push(TransportRequestDetailScreen(listingId: it.id)));
              }
              final l = it as ProductListing;
              void open() => _push(ProductListingDetailScreen(listingId: l.id, listingType: l.listingType));
              return l.isOffer
                  ? ProductCard(listing: l, showOwner: false, showStatus: true, onTap: open)
                  : NeedCard(listing: l, showOwner: false, showStatus: true, onTap: open);
            },
          );
        },
      ),
    );
  }
}
