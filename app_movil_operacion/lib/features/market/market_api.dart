import '../../core/api/api_client.dart';
import '../../core/api/api_exception.dart';
import '../../core/util/json_utils.dart';
import '../transport/transport_models.dart' show PageResult;
import 'market_models.dart';

/// Endpoints del marketplace de productos y de transporte, y negociaciones (contracts §5.1, §9, §10).
/// Las reglas (cantidades, turnos, precios FIXED) las aplica el backend; la app solo prevalida formatos.
class MarketApi {
  MarketApi(this._api);

  final ApiClient _api;

  final Map<String, ProductListing> _productCache = {};
  final Map<String, TransportListing> _transportCache = {};

  // ---------- Productos ----------

  /// `GET /product-listings?listingType=&productType=&location=&status=&participantId=`.
  Future<PageResult<ProductListing>> searchProducts({
    String? listingType,
    String? productType,
    String? location,
    String? status = 'ACTIVE',
    String? participantId,
    int size = 50,
  }) async {
    final body = await _api.get('/product-listings', query: {
      'listingType': listingType,
      'productType': productType,
      'location': location,
      'status': status,
      'participantId': participantId,
      'size': size,
    });
    return PageResult.fromJson(body as Map<String, dynamic>, ProductListing.fromSummary);
  }

  Future<ProductListing> getOffer(String id) async =>
      _productCache[id] = ProductListing.fromOffer(await _api.get('/offers/$id') as Map<String, dynamic>);

  Future<ProductListing> getPurchaseRequest(String id) async =>
      _productCache[id] = ProductListing.fromPurchaseRequest(await _api.get('/purchase-requests/$id') as Map<String, dynamic>);

  Future<ProductListing> getProductListing(String id, String listingType) =>
      listingType == ListingType.offer ? getOffer(id) : getPurchaseRequest(id);

  /// Una negociación solo trae `listingId`: se prueba como oferta y, si no existe, como demanda.
  Future<ProductListing> resolveProductListing(String id) async {
    final cached = _productCache[id];
    if (cached != null) return cached;
    try {
      return await getOffer(id);
    } on ApiException catch (e) {
      if (e.statusCode != 404) rethrow;
      return getPurchaseRequest(id);
    }
  }

  /// `POST /offers`.
  Future<ProductListing> createOffer(Map<String, dynamic> body) async =>
      ProductListing.fromOffer(await _api.post('/offers', body) as Map<String, dynamic>);

  /// `POST /purchase-requests`.
  Future<ProductListing> createPurchaseRequest(Map<String, dynamic> body) async =>
      ProductListing.fromPurchaseRequest(await _api.post('/purchase-requests', body) as Map<String, dynamic>);

  /// `POST /product-listings/{id}/close`.
  Future<void> closeProductListing(String id, String participantId) async {
    await _api.post('/product-listings/$id/close', {'participantId': participantId});
    _productCache.remove(id);
  }

  // ---------- Transporte ----------

  /// `GET /transport-listings?listingType=&location=&status=&participantId=`.
  Future<PageResult<TransportListing>> searchTransport({
    String? listingType,
    String? location,
    String? status = 'ACTIVE',
    String? participantId,
    int size = 50,
  }) async {
    final body = await _api.get('/transport-listings', query: {
      'listingType': listingType,
      'location': location,
      'status': status,
      'participantId': participantId,
      'size': size,
    });
    return PageResult.fromJson(body as Map<String, dynamic>, TransportListing.fromSummary);
  }

  Future<TransportListing> getTransportRequest(String id) async =>
      _transportCache[id] = TransportListing.fromRequest(await _api.get('/transport-requests/$id') as Map<String, dynamic>);

  Future<TransportListing> getTransportOffer(String id) async =>
      _transportCache[id] = TransportListing.fromOffer(await _api.get('/transport-offers/$id') as Map<String, dynamic>);

  Future<TransportListing> resolveTransportListing(String id) async {
    final cached = _transportCache[id];
    if (cached != null) return cached;
    try {
      return await getTransportRequest(id);
    } on ApiException catch (e) {
      if (e.statusCode != 404) rethrow;
      return getTransportOffer(id);
    }
  }

  /// `POST /transport-requests`.
  Future<TransportListing> createTransportRequest(Map<String, dynamic> body) async =>
      TransportListing.fromRequest(await _api.post('/transport-requests', body) as Map<String, dynamic>);

  /// `POST /transport-listings/{id}/close`.
  Future<void> closeTransportListing(String id, String participantId) async {
    await _api.post('/transport-listings/$id/close', {'participantId': participantId});
    _transportCache.remove(id);
  }

  // ---------- Negociaciones ----------

  /// `POST /product-listings/{id}/negotiations` (cotización inicial).
  Future<Negotiation> openProductNegotiation(String listingId, Map<String, dynamic> body) async =>
      Negotiation.fromJson(await _api.post('/product-listings/$listingId/negotiations', body) as Map<String, dynamic>);

  /// `POST /transport-listings/{id}/negotiations`.
  Future<Negotiation> openTransportNegotiation(String listingId, Map<String, dynamic> body) async =>
      Negotiation.fromJson(await _api.post('/transport-listings/$listingId/negotiations', body) as Map<String, dynamic>);

  /// `GET /negotiations?participantId=` (el operador solo puede listar las propias).
  Future<PageResult<Negotiation>> listNegotiations({required String participantId, String? listingId, String? status, String? market, int size = 50}) async {
    final body = await _api.get('/negotiations', query: {
      'participantId': participantId,
      'listingId': listingId,
      'status': status,
      'market': market,
      'size': size,
    });
    return PageResult.fromJson(body as Map<String, dynamic>, Negotiation.fromJson);
  }

  Future<Negotiation> getNegotiation(String id) async =>
      Negotiation.fromJson(await _api.get('/negotiations/$id') as Map<String, dynamic>);

  /// `POST /negotiations/{id}/counteroffers`. Los campos omitidos conservan el valor anterior.
  Future<Negotiation> counteroffer(String id, Map<String, dynamic> body) async =>
      Negotiation.fromJson(await _api.post('/negotiations/$id/counteroffers', body) as Map<String, dynamic>);

  /// `POST /negotiations/{id}/accept` → `AcceptanceResponse`; se devuelve la negociación actualizada.
  Future<Negotiation> accept(String id, String participantId) async {
    final r = await _api.post('/negotiations/$id/accept', {'participantId': participantId}) as Map<String, dynamic>;
    return Negotiation.fromJson(r['negotiation'] as Map<String, dynamic>);
  }

  Future<Negotiation> reject(String id, String participantId, {String? reason}) async =>
      Negotiation.fromJson(await _api.post('/negotiations/$id/reject', {'participantId': participantId, 'reason': reason}) as Map<String, dynamic>);

  Future<Negotiation> cancel(String id, String participantId, {String? reason}) async =>
      Negotiation.fromJson(await _api.post('/negotiations/$id/cancel', {'participantId': participantId, 'reason': reason}) as Map<String, dynamic>);

  // ---------- Mapa ----------

  /// `GET /map/participants?role=` (ADR-047).
  Future<List<MapParticipant>> mapParticipants({String? role}) async =>
      parseList(await _api.get('/map/participants', query: {'role': role}), MapParticipant.fromJson);

  // ---------- Acuerdos ----------

  /// `GET /commercial-agreements?participantId=`.
  Future<PageResult<CommercialAgreement>> listCommercialAgreements({required String participantId, String? status, int size = 50}) async {
    final body = await _api.get('/commercial-agreements', query: {'participantId': participantId, 'status': status, 'size': size});
    return PageResult.fromJson(body as Map<String, dynamic>, CommercialAgreement.fromJson);
  }

  Future<CommercialAgreement> getCommercialAgreement(String id) async =>
      CommercialAgreement.fromJson(await _api.get('/commercial-agreements/$id') as Map<String, dynamic>);
}
