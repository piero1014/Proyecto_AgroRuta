package site.clikplus.App_AgroRuta.realtime;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Sobre de evento en tiempo real (contracts/realtime-events.md). Se publica SOLO despues de que la operacion REST
 * se persistio. {@code payload} lleva solo lo necesario para actualizar la vista; el detalle se consulta por REST.
 * Las fechas viajan como texto ISO-8601 para no depender de la configuracion del conversor JSON.
 */
public record RealtimeEvent(String eventId, String eventType, String occurredAt, UUID entityId, UUID actorParticipantId,
        Map<String, Object> payload) {

    public static RealtimeEvent of(String type, UUID entityId, UUID actor, Map<String, Object> payload) {
        return new RealtimeEvent(UUID.randomUUID().toString(), type, Instant.now().toString(), entityId, actor, payload);
    }
}
