package site.clikplus.App_AgroRuta.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.jayway.jsonpath.JsonPath;

/**
 * Sprint 7 (ADR-046/047) con seguridad ACTIVA y servidor real: STOMP autenticado con el JWT, eventos privados solo
 * para las partes, mercado por tema, suscripciones prohibidas y mapa con consentimiento.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "agroruta.security.enabled=true",
        "agroruta.security.jwt-secret=solo-para-pruebas-automatizadas-0123456789abcdef",
        "agroruta.security.bootstrap-admin-username=admin.test",
        "agroruta.security.bootstrap-admin-password=Admin-Test-2026" })
class RealtimeAndMapFlowTest {

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newHttpClient();
    private final WebSocketStompClient stomp = new WebSocketStompClient(new StandardWebSocketClient());
    private final List<StompSession> sessions = new java.util.ArrayList<>();

    RealtimeAndMapFlowTest() {
        stomp.setMessageConverter(new JacksonJsonMessageConverter());
    }

    @AfterEach
    void close() {
        sessions.forEach(s -> {
            if (s.isConnected()) {
                s.disconnect();
            }
        });
        stomp.stop();
    }

    // ------------------------------------------------------------------ REST

    private HttpResponse<String> call(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String[] register(String role, String email, String profile) throws Exception {
        HttpResponse<String> r = call("POST", "/api/v1/auth/register", null, "{\"role\":\"" + role
                + "\",\"displayName\":\"RT " + role + "\",\"email\":\"" + email + "\",\"password\":\"Clave-Segura-1\",\"profile\":"
                + profile + "}");
        assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
        return new String[] { JsonPath.read(r.body(), "$.user.participantId"), JsonPath.read(r.body(), "$.accessToken") };
    }

    // ------------------------------------------------------------------ STOMP

    private StompSession connect(String token) throws Exception {
        StompHeaders connect = new StompHeaders();
        if (token != null) {
            connect.add("Authorization", "Bearer " + token);
        }
        StompSession s = stomp.connectAsync(URI.create("ws://localhost:" + port + "/ws"), new WebSocketHttpHeaders(), connect,
                new StompSessionHandlerAdapter() {
                }).get(5, TimeUnit.SECONDS);
        sessions.add(s);
        return s;
    }

    @SuppressWarnings("unchecked")
    private BlockingQueue<Map<String, Object>> subscribe(StompSession s, String destination) {
        BlockingQueue<Map<String, Object>> q = new LinkedBlockingQueue<>();
        s.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                q.add((Map<String, Object>) payload);
            }
        });
        return q;
    }

    /** Espera el siguiente evento del tipo indicado (ignora otros). */
    private static Map<String, Object> next(BlockingQueue<Map<String, Object>> q, String type) throws InterruptedException {
        long until = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < until) {
            Map<String, Object> e = q.poll(200, TimeUnit.MILLISECONDS);
            if (e != null && type.equals(e.get("eventType"))) {
                return e;
            }
        }
        throw new AssertionError("No llego el evento " + type);
    }

    @Test
    @SuppressWarnings("unchecked")
    void stompAuthPrivateEventsMarketTopicsAndMap() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String today = LocalDate.now(ZoneId.of("America/Lima")).plusDays(2).toString();
        String[] producer = register("PRODUCER", "p." + tag + "@rt.pe", "{\"documentType\":\"DNI\",\"documentNumber\":\"45678912\","
                + "\"phone\":\"987654321\",\"location\":{\"description\":\"Lurin\",\"latitude\":-12.274561,\"longitude\":-76.870123},"
                + "\"operationZone\":\"Lurin\",\"mainProducts\":[\"BANANA\"],\"showOnMap\":true}");
        String[] collector = register("COLLECTOR", "c." + tag + "@rt.pe", "{\"documentType\":\"RUC\",\"documentNumber\":\"20123456789\","
                + "\"phone\":\"987111222\",\"location\":{\"description\":\"Chorrillos\",\"latitude\":-12.17,\"longitude\":-77.02},"
                + "\"businessType\":\"Centro de acopio\",\"mainProducts\":[\"BANANA\"]}");
        String[] stranger = register("CARRIER", "t." + tag + "@rt.pe", "{\"documentType\":\"DNI\",\"documentNumber\":\"11112222\","
                + "\"phone\":\"987333444\",\"location\":{\"description\":\"Callao\"},\"operationZone\":\"Callao\","
                + "\"vehicleType\":\"Camion\",\"vehicleCapacity\":1000,\"vehicleCapacityUnit\":\"KG\"}");

        // --- Autenticacion del CONNECT ---
        assertThatThrownBy(() -> connect(null)).as("sin token").isInstanceOf(Exception.class);
        assertThatThrownBy(() -> connect("token-invalido")).as("token invalido").isInstanceOf(Exception.class);

        StompSession ps = connect(producer[1]);
        StompSession cs = connect(collector[1]);
        StompSession ss = connect(stranger[1]);
        BlockingQueue<Map<String, Object>> producerEvents = subscribe(ps, "/user/queue/events");
        BlockingQueue<Map<String, Object>> producerMarket = subscribe(ps, "/topic/market/purchase-requests");
        BlockingQueue<Map<String, Object>> collectorEvents = subscribe(cs, "/user/queue/events");
        BlockingQueue<Map<String, Object>> strangerEvents = subscribe(ss, "/user/queue/events");
        // Fiscalizador (ADR-048): solo avisos de supervision, sin payload de negocio
        String admin = JsonPath.read(call("POST", "/api/v1/auth/login", null,
                "{\"username\":\"admin.test\",\"password\":\"Admin-Test-2026\"}").body(), "$.accessToken");
        assertThat(call("POST", "/api/v1/users", admin, "{\"username\":\"fiscal." + tag + "\",\"password\":\"Clave-Segura-1\","
                + "\"role\":\"REGULATOR\"}").statusCode()).isEqualTo(201);
        String regulator = JsonPath.read(call("POST", "/api/v1/auth/login", null, "{\"username\":\"fiscal." + tag
                + "\",\"password\":\"Clave-Segura-1\"}").body(), "$.accessToken");
        StompSession rs = connect(regulator);
        BlockingQueue<Map<String, Object>> oversight = subscribe(rs, "/topic/oversight/activity");
        Thread.sleep(300); // las suscripciones llegan al broker

        // --- Mercado: el acopiador publica una necesidad con coordenadas ---
        HttpResponse<String> need = call("POST", "/api/v1/purchase-requests", collector[1], "{\"buyerParticipantId\":\"" + collector[0]
                + "\",\"actingCapability\":\"COLLECTOR\",\"productType\":\"BANANA\",\"requestedQuantity\":80,\"unit\":\"KG\","
                + "\"deliveryLocation\":{\"description\":\"Chorrillos\",\"latitude\":-12.17,\"longitude\":-77.02},"
                + "\"requiredAt\":\"" + today + "\",\"targetPrice\":3.5,\"currency\":\"PEN\"}");
        assertThat(need.statusCode()).as(need.body()).isEqualTo(201);
        String needId = JsonPath.read(need.body(), "$.id");
        Map<String, Object> created = next(producerMarket, "market.listing.created");
        assertThat(created.get("entityId")).isEqualTo(needId);
        Map<String, Object> payload = (Map<String, Object>) created.get("payload");
        assertThat(payload.get("productType")).isEqualTo("BANANA");
        assertThat(((Number) payload.get("latitude")).doubleValue()).isEqualTo(-12.17);
        assertThat(payload.get("listingType")).isEqualTo("PURCHASE_REQUEST");
        assertThat(created.get("occurredAt")).asString().endsWith("Z");

        // Coordenadas tambien en la busqueda (cambio aditivo del resumen)
        HttpResponse<String> search = call("GET", "/api/v1/product-listings?listingType=PURCHASE_REQUEST&size=100", producer[1], null);
        List<Double> lats = JsonPath.read(search.body(), "$.content[?(@.id=='" + needId + "')].latitude");
        assertThat(lats).containsExactly(-12.17);

        // --- Negociacion: solo las partes reciben el evento ---
        HttpResponse<String> open = call("POST", "/api/v1/product-listings/" + needId + "/negotiations", producer[1],
                "{\"participantId\":\"" + producer[0] + "\",\"actingCapability\":\"PRODUCER\",\"quantity\":80,\"unit\":\"KG\","
                        + "\"unitPrice\":3.6,\"currency\":\"PEN\"}");
        assertThat(open.statusCode()).as(open.body()).isEqualTo(201);
        String negId = JsonPath.read(open.body(), "$.id");
        Map<String, Object> toCollector = next(collectorEvents, "negotiation.created");
        assertThat(toCollector.get("entityId")).isEqualTo(negId);
        assertThat(toCollector.get("actorParticipantId")).isEqualTo(producer[0]);
        assertThat(((Map<String, Object>) toCollector.get("payload")).get("awaitingResponseFrom")).isEqualTo(collector[0]);
        next(producerEvents, "negotiation.created");

        call("POST", "/api/v1/negotiations/" + negId + "/counteroffers", collector[1],
                "{\"participantId\":\"" + collector[0] + "\",\"unitPrice\":3.4}");
        Map<String, Object> counter = next(producerEvents, "negotiation.counteroffered");
        assertThat(((Number) ((Map<String, Object>) counter.get("payload")).get("unitPrice")).doubleValue()).isEqualTo(3.4);

        call("POST", "/api/v1/negotiations/" + negId + "/accept", producer[1], "{\"participantId\":\"" + producer[0] + "\"}");
        Map<String, Object> accepted = next(collectorEvents, "negotiation.accepted");
        assertThat(((Map<String, Object>) accepted.get("payload")).get("commercialAgreementId")).isNotNull();
        next(producerMarket, "market.listing.updated");
        Map<String, Object> notice = next(oversight, "market.listing.created");
        assertThat(notice.get("entityId")).isEqualTo(needId);
        assertThat((Map<String, Object>) notice.get("payload")).as("sin datos de negocio").isEmpty();

        // Un tercero no recibe nada privado
        Map<String, Object> leaked = strangerEvents.poll(1, TimeUnit.SECONDS);
        assertThat(leaked).as("el transportista no es parte").isNull();

        // --- Suscripcion prohibida: el servidor cierra la sesion ---
        StompSession bad = connect(stranger[1]);
        subscribe(bad, "/topic/negotiations/" + negId);
        Thread.sleep(800);
        assertThat(bad.isConnected()).as("destino no autorizado").isFalse();
        StompSession regMarket = connect(regulator);
        subscribe(regMarket, "/topic/market/offers");
        StompSession opOversight = connect(stranger[1]);
        subscribe(opOversight, "/topic/oversight/activity");
        Thread.sleep(800);
        assertThat(regMarket.isConnected()).as("el fiscalizador no recibe el mercado").isFalse();
        assertThat(opOversight.isConnected()).as("el operador no recibe la supervision").isFalse();

        // --- Mapa: solo quien dio consentimiento, sin datos de contacto y con coordenadas redondeadas ---
        HttpResponse<String> map = call("GET", "/api/v1/map/participants", stranger[1], null);
        assertThat(map.statusCode()).isEqualTo(200);
        assertThat(map.body()).contains(producer[0]).doesNotContain(collector[0]).doesNotContain(stranger[0])
                .doesNotContain("987654321").doesNotContain("45678912").doesNotContain("@rt.pe");
        List<Double> mapLat = JsonPath.read(map.body(), "$[?(@.participantId=='" + producer[0] + "')].latitude");
        assertThat(mapLat).containsExactly(-12.275);
        assertThat(call("GET", "/api/v1/map/participants", null, null).statusCode()).isEqualTo(401);
    }
}
