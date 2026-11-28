import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:latlong2/latlong.dart';

import '../../app_services.dart';
import '../../core/realtime/realtime_widgets.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_theme.dart';
import '../../core/ui/components.dart';
import '../../core/ui/error_presenter.dart';
import '../../core/util/catalog.dart';
import '../../core/util/formatters.dart';
import '../market/market_models.dart';
import '../market/screens/listing_detail_screen.dart';
import '../market/widgets/market_cards.dart';
import '../profile/profile_models.dart';

/// Categorías del mercado geográfico.
enum MapCategory {
  products('Productos', '🟢', AppColors.green),
  needs('Necesidades', '🔵', AppColors.info),
  loads('Cargas', '📦', AppColors.warning),
  carriers('Transportistas', '🚚', AppColors.darkGreen),
  collectors('Acopiadores', '🏪', AppColors.darkGreen),
  producers('Productores', '🌱', AppColors.darkGreen);

  const MapCategory(this.label, this.emoji, this.color);

  final String label;
  final String emoji;
  final Color color;

  /// Categorías activas por defecto según la pregunta principal de cada rol.
  static Set<MapCategory> defaultsFor(AppRole role) => switch (role) {
        AppRole.producer => {needs, collectors, carriers},
        AppRole.carrier => {loads, producers, collectors},
        AppRole.collector => {products, producers, carriers},
      };
}

/// Elemento dibujable: una publicación o un participante.
class MapItem {
  MapItem({required this.category, required this.point, required this.title, required this.emoji, this.listing, this.transport, this.participant});

  final MapCategory category;
  final LatLng point;
  final String title;
  final String emoji;
  final ProductListing? listing;
  final TransportListing? transport;
  final MapParticipant? participant;

  String get description =>
      listing?.locationDescription ?? transport?.originDescription ?? participant?.locationDescription ?? '';
}

/// Mapa del mercado (ADR-047) con flutter_map + OpenStreetMap.
/// - Productos, necesidades y cargas: publicaciones ACTIVAS con coordenadas (las que no tienen no se dibujan).
/// - Transportistas, acopiadores y productores: solo quienes aceptaron aparecer (`showOnMap`), ubicación aproximada.
/// - Nuevas publicaciones llegan en vivo por WebSocket.
class MapScreen extends StatefulWidget {
  const MapScreen({super.key});

  @override
  State<MapScreen> createState() => _MapScreenState();
}

class _MapScreenState extends State<MapScreen> with RealtimeListener {
  static const _lima = LatLng(-12.0464, -77.0428);

  final _s = AppServices.instance;
  final _map = MapController();
  final _search = TextEditingController();
  late Set<MapCategory> _visible = MapCategory.defaultsFor(_s.session.role);
  List<MapItem> _items = [];
  int _withoutCoords = 0;
  bool _loading = true;
  Object? _error;
  MapItem? _selected;

  String get _me => _s.session.participantId!;

  @override
  void initState() {
    super.initState();
    _load();
    listenRealtime((e) => e.isMarket, (e) {
      if (e.eventType == 'market.listing.created' && e.actorParticipantId != _me && e.numValue('latitude') != null) {
        showSnack(context, 'Nueva publicación en el mapa');
      }
      _load();
    });
  }

  @override
  void dispose() {
    _search.dispose();
    _map.dispose();
    super.dispose();
  }

  String get _question => switch (_s.session.role) {
        AppRole.producer => '¿Dónde necesitan mis productos?',
        AppRole.carrier => '¿Dónde hay cargas que puedo transportar?',
        AppRole.collector => '¿Dónde están los productos que necesito?',
      };

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final (offers, needs, loads, people) = await (
        _s.market.searchProducts(listingType: ListingType.offer, size: 100),
        _s.market.searchProducts(listingType: ListingType.purchaseRequest, size: 100),
        _s.market.searchTransport(listingType: ListingType.transportRequest, size: 100),
        _s.market.mapParticipants(),
      ).wait;
      final items = <MapItem>[];
      var without = 0;
      for (final l in [...offers.content, ...needs.content]) {
        if (l.participantId == _me) continue;
        if (!l.hasCoordinates) {
          without++;
          continue;
        }
        items.add(MapItem(
          category: l.isOffer ? MapCategory.products : MapCategory.needs,
          point: LatLng(l.latitude!, l.longitude!),
          title: l.product.label,
          emoji: l.product.emoji,
          listing: l,
        ));
      }
      for (final t in loads.content) {
        if (t.participantId == _me) continue;
        if (!t.hasCoordinates) {
          without++;
          continue;
        }
        items.add(MapItem(category: MapCategory.loads, point: LatLng(t.latitude!, t.longitude!), title: t.cargoDescription ?? 'Carga', emoji: '📦', transport: t));
      }
      for (final p in people) {
        if (p.participantId == _me) continue;
        final cat = switch (p.role) {
          'CARRIER' => MapCategory.carriers,
          'COLLECTOR' => MapCategory.collectors,
          _ => MapCategory.producers,
        };
        items.add(MapItem(category: cat, point: LatLng(p.latitude, p.longitude), title: p.displayName, emoji: cat.emoji, participant: p));
      }
      if (!mounted) return;
      setState(() {
        _items = items;
        _withoutCoords = without;
        _loading = false;
      });
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e;
          _loading = false;
        });
      }
    }
  }

  LatLng get _initialCenter {
    final f = _s.session.profile?.fields;
    return f?.latitude != null ? LatLng(f!.latitude!, f.longitude!) : _lima;
  }

  /// Búsqueda local por descripción de ubicación o título (no se usa un servicio de geocodificación).
  void _find() {
    final q = _search.text.trim().toLowerCase();
    if (q.isEmpty) return;
    final hit = _items.where((i) => _visible.contains(i.category)).where((i) => i.description.toLowerCase().contains(q) || i.title.toLowerCase().contains(q)).firstOrNull;
    if (hit == null) {
      showSnack(context, 'No hay resultados visibles para "${_search.text.trim()}"');
      return;
    }
    _map.move(hit.point, 13);
    setState(() => _selected = hit);
  }

  Future<void> _myLocation() async {
    try {
      final src = _s.tracking.location;
      await src.ensurePermission();
      final fix = await src.current();
      _map.move(LatLng(fix.latitude, fix.longitude), 12);
    } catch (e) {
      if (mounted) showSnack(context, PresentedError.of(e).title);
    }
  }

  @override
  Widget build(BuildContext context) {
    final visible = _items.where((i) => _visible.contains(i.category)).toList();
    return Scaffold(
      body: SafeArea(
        child: Stack(children: [
          FlutterMap(
            mapController: _map,
            options: MapOptions(
              initialCenter: _initialCenter,
              initialZoom: 10,
              onTap: (_, _) => setState(() => _selected = null),
            ),
            children: [
              TileLayer(
                urlTemplate: 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
                userAgentPackageName: 'site.clikplus.agroruta_operacion',
              ),
              MarkerLayer(markers: [
                for (final i in visible)
                  Marker(
                    point: i.point,
                    width: 44,
                    height: 44,
                    child: GestureDetector(
                      key: Key('marker_${i.category.name}_${i.listing?.id ?? i.transport?.id ?? i.participant?.participantId}'),
                      onTap: () => setState(() => _selected = i),
                      child: _MarkerBubble(item: i, selected: identical(i, _selected)),
                    ),
                  ),
              ]),
              const RichAttributionWidget(attributions: [TextSourceAttribution('OpenStreetMap contributors')]),
            ],
          ),
          // Barra superior: pregunta, búsqueda y filtros.
          Positioned(
            left: 12,
            right: 12,
            top: 8,
            child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
              Container(
                padding: const EdgeInsets.fromLTRB(14, 10, 14, 10),
                decoration: AppCardStyles.surface(),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Row(children: [
                    const Text('MAPA', style: AppTextStyles.sectionLabel),
                    const Spacer(),
                    const RealtimeIndicator(),
                  ]),
                  Text(_question, style: AppTextStyles.cardTitle),
                  const SizedBox(height: 8),
                  TextField(
                    controller: _search,
                    textInputAction: TextInputAction.search,
                    onSubmitted: (_) => _find(),
                    decoration: InputDecoration(
                      isDense: true,
                      hintText: 'Buscar ubicación (p. ej. Chorrillos)',
                      prefixIcon: const Icon(Icons.search),
                      suffixIcon: IconButton(icon: const Icon(Icons.arrow_forward), onPressed: _find),
                    ),
                  ),
                ]),
              ),
              const SizedBox(height: 8),
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: Row(children: [
                  for (final c in MapCategory.values)
                    Padding(
                      padding: const EdgeInsets.only(right: 6),
                      child: FilterChip(
                        key: Key('filter_${c.name}'),
                        label: Text('${c.emoji} ${c.label} (${_items.where((i) => i.category == c).length})'),
                        selected: _visible.contains(c),
                        onSelected: (on) => setState(() {
                          _visible = {..._visible};
                          on ? _visible.add(c) : _visible.remove(c);
                          if (_selected != null && !_visible.contains(_selected!.category)) _selected = null;
                        }),
                      ),
                    ),
                ]),
              ),
              if (_loading) const Padding(padding: EdgeInsets.only(top: 8), child: LinearProgressIndicator()),
              if (_error != null)
                Padding(
                  padding: const EdgeInsets.only(top: 8),
                  child: AppCard(
                    margin: EdgeInsets.zero,
                    onTap: _load,
                    child: Row(children: [
                      const Icon(Icons.cloud_off, color: AppColors.danger),
                      const SizedBox(width: 8),
                      Expanded(child: Text('No pudimos cargar el mapa. ${PresentedError.of(_error!).title}', style: AppTextStyles.body)),
                      const Text('Reintentar', style: TextStyle(color: AppColors.darkGreen, fontWeight: FontWeight.w700)),
                    ]),
                  ),
                ),
            ]),
          ),
          // Botones de mapa.
          Positioned(
            right: 12,
            bottom: _selected == null ? 24 : 260,
            child: Column(children: [
              FloatingActionButton.small(heroTag: 'reload', tooltip: 'Actualizar', onPressed: _load, child: const Icon(Icons.refresh)),
              const SizedBox(height: 8),
              FloatingActionButton.small(heroTag: 'me', tooltip: 'Mi ubicación', onPressed: _myLocation, child: const Icon(Icons.my_location)),
            ]),
          ),
          if (_selected == null && !_loading && _error == null && (visible.isEmpty || _withoutCoords > 0))
            Positioned(
              left: 12,
              right: 70,
              bottom: 24,
              child: Container(
                padding: const EdgeInsets.all(10),
                decoration: AppCardStyles.surface(),
                child: Text(
                  visible.isEmpty
                      ? 'No hay elementos con ubicación en las categorías elegidas.'
                      : '$_withoutCoords publicación(es) sin coordenadas no aparecen en el mapa.',
                  style: AppTextStyles.muted,
                ),
              ),
            ),
          if (_selected != null) Positioned(left: 12, right: 12, bottom: 12, child: _SelectedCard(item: _selected!, onChanged: _load)),
        ]),
      ),
    );
  }
}

class _MarkerBubble extends StatelessWidget {
  const _MarkerBubble({required this.item, required this.selected});

  final MapItem item;
  final bool selected;

  @override
  Widget build(BuildContext context) => AnimatedScale(
        scale: selected ? 1.25 : 1,
        duration: const Duration(milliseconds: 150),
        child: Container(
          alignment: Alignment.center,
          decoration: BoxDecoration(
            color: AppColors.white,
            shape: BoxShape.circle,
            border: Border.all(color: item.category.color, width: selected ? 3 : 2),
            boxShadow: const [BoxShadow(color: Color(0x33000000), blurRadius: 6, offset: Offset(0, 2))],
          ),
          child: Text(item.emoji, style: const TextStyle(fontSize: 20)),
        ),
      );
}

/// Tarjeta inferior del marcador seleccionado, con la acción principal.
class _SelectedCard extends StatelessWidget {
  const _SelectedCard({required this.item, required this.onChanged});

  final MapItem item;
  final VoidCallback onChanged;

  Future<void> _open(BuildContext context, Widget screen) async {
    await Navigator.push(context, MaterialPageRoute(builder: (_) => screen));
    onChanged();
  }

  @override
  Widget build(BuildContext context) {
    final l = item.listing;
    final t = item.transport;
    final p = item.participant;
    final (header, lines, action, onAction) = switch (item.category) {
      MapCategory.products => (
          '🟢 PRODUCTO',
          [l!.product.label, '${formatQuantity(l.availableQuantity, l.unit)} disponibles', formatUnitPrice(l.price, l.currency, l.unit), '📍 ${l.locationDescription}'],
          'Ver producto',
          () => _open(context, ProductListingDetailScreen(listingId: l.id, listingType: l.listingType)),
        ),
      MapCategory.needs => (
          '🔵 NECESIDAD',
          [l!.product.label, '${formatQuantity(l.availableQuantity, l.unit)} requeridos', l.price == null ? 'Precio a convenir' : 'Hasta ${formatUnitPrice(l.price, l.currency, l.unit)}', '📍 ${l.locationDescription}'],
          'Ver necesidad',
          () => _open(context, ProductListingDetailScreen(listingId: l.id, listingType: l.listingType)),
        ),
      MapCategory.loads => (
          '📦 CARGA',
          [t!.cargoDescription ?? 'Carga', formatQuantity(t.quantity, t.unit), '${t.originDescription} → ${t.destinationDescription ?? '—'}', t.price == null ? 'Sin precio sugerido' : 'Precio sugerido: ${formatMoney(t.price, t.currency)}'],
          'Ver carga',
          () => _open(context, TransportRequestDetailScreen(listingId: t.id)),
        ),
      _ => (
          switch (item.category) {
            MapCategory.carriers => '🚚 TRANSPORTISTA',
            MapCategory.collectors => '🏪 ACOPIADOR',
            _ => '🌱 PRODUCTOR',
          },
          [
            p!.displayName,
            if (p.vehicleType != null) '${p.vehicleType} · capacidad ${formatQuantity(p.vehicleCapacity, p.vehicleCapacityUnit)}',
            if (p.mainProducts.isNotEmpty) p.mainProducts.map((c) => '${productInfo(c).emoji} ${productInfo(c).label}').join('  '),
            '${p.activeListings} publicación(es) activa(s)',
            '📍 ${p.operationZone ?? p.locationDescription}',
          ],
          'Ver perfil',
          () => _showParticipant(context, p),
        ),
    };
    return Material(
      color: Colors.transparent,
      child: Container(
        key: const Key('mapSelectedCard'),
        padding: const EdgeInsets.all(14),
        decoration: AppCardStyles.surface(highlighted: true),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, mainAxisSize: MainAxisSize.min, children: [
          Text(header, style: TextStyle(fontSize: 12, fontWeight: FontWeight.w800, letterSpacing: 1, color: item.category.color)),
          const SizedBox(height: 4),
          Text(lines.first, style: AppTextStyles.cardTitle),
          for (final line in lines.skip(1)) Text(line, maxLines: 1, overflow: TextOverflow.ellipsis, style: AppTextStyles.body),
          if (l != null || t != null) ...[
            const SizedBox(height: 4),
            ParticipantName(l?.participantId ?? t!.participantId, prefix: 'Publica: '),
          ] else
            const Padding(padding: EdgeInsets.only(top: 4), child: ReputationLabel()),
          const SizedBox(height: 10),
          PrimaryButton(label: action, onPressed: onAction),
        ]),
      ),
    );
  }

  void _showParticipant(BuildContext context, MapParticipant p) => showModalBottomSheet<void>(
        context: context,
        showDragHandle: true,
        backgroundColor: AppColors.white,
        builder: (_) => Padding(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
          child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(p.displayName, style: AppTextStyles.headline),
            const SizedBox(height: 4),
            Row(children: [
              StatusBadge(AppRole.fromCode(p.role)?.label ?? p.role, tone: BadgeTone.active, dot: false),
              const SizedBox(width: 8),
              const ReputationLabel(),
            ]),
            const SizedBox(height: 12),
            InfoPill(Icons.place_outlined, p.locationDescription),
            if (p.operationZone != null) Padding(padding: const EdgeInsets.only(top: 6), child: InfoPill(Icons.map_outlined, 'Zona: ${p.operationZone}')),
            if (p.vehicleType != null)
              Padding(
                padding: const EdgeInsets.only(top: 6),
                child: InfoPill(Icons.local_shipping_outlined, '${p.vehicleType} · ${formatQuantity(p.vehicleCapacity, p.vehicleCapacityUnit)}'),
              ),
            if (p.mainProducts.isNotEmpty) ...[
              const SizedBox(height: 10),
              Wrap(spacing: 6, runSpacing: 6, children: [
                for (final c in p.mainProducts) Chip(label: Text('${productInfo(c).emoji} ${productInfo(c).label}'), visualDensity: VisualDensity.compact),
              ]),
            ],
            const SizedBox(height: 10),
            Text('${p.activeListings} publicación(es) activa(s) en el mercado', style: AppTextStyles.body),
            const SizedBox(height: 6),
            const Text('Los datos de contacto no se publican: negocia desde una publicación.', style: AppTextStyles.muted),
          ]),
        ),
      );
}
