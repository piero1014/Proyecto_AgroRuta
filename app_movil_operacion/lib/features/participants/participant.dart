import '../../core/api/api_client.dart';
import '../../core/util/json_utils.dart';

/// `ParticipantResponse` (contracts/domain-contracts.md §8).
class Participant {
  Participant({
    required this.id,
    required this.displayName,
    required this.participantType,
    required this.capabilities,
    required this.status,
    this.registeredAt,
  });

  final String id;
  final String displayName;
  final String participantType;
  final List<String> capabilities;
  final String status;
  final DateTime? registeredAt;

  bool has(String capability) => capabilities.contains(capability);

  factory Participant.fromJson(Map<String, dynamic> j) => Participant(
        id: j['id'] as String,
        displayName: j['displayName'] as String,
        participantType: j['participantType'] as String,
        capabilities: (j['capabilities'] as List? ?? const []).cast<String>(),
        status: j['status'] as String,
        registeredAt: parseInstant(j['registeredAt']),
      );
}

/// Etiquetas en español de las capacidades del contrato.
String capabilityLabel(String c) => switch (c) {
      'PRODUCER' => 'Productor',
      'INTERMEDIARY' => 'Intermediario',
      'COLLECTOR' => 'Acopiador',
      'BUYER' => 'Comprador',
      'SELLER' => 'Vendedor',
      'CARRIER' => 'Transportista',
      _ => c,
    };

class ParticipantsApi {
  ParticipantsApi(this._api);

  final ApiClient _api;

  Future<Participant> get(String id) async =>
      Participant.fromJson(await _api.get('/participants/$id') as Map<String, dynamic>);

  /// `GET /api/v1/participants?capability=&page=&size=` (paginado, tamaño máx. 100).
  Future<List<Participant>> list({String? capability, int size = 100}) async {
    final body = await _api.get('/participants', query: {'capability': capability, 'size': size}) as Map<String, dynamic>;
    return parseList(body['content'], Participant.fromJson);
  }
}
