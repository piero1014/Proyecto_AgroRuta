package site.clikplus.App_AgroRuta.oversight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

/**
 * Sprint 8 (ADR-048/049) con seguridad ACTIVA: panel, publicaciones con antiguedad, directorio, historial,
 * trazabilidad de lote (origen -> transporte -> destino), mapa, exportacion CSV con filtros, recortes del
 * fiscalizador, auditoria y gestion de datos antiguos. Usa un tipo de producto propio (OVRFRUIT) para que los
 * conteos filtrados sean exactos aunque la base H2 sea compartida con otras pruebas.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "agroruta.security.enabled=true",
        "agroruta.security.jwt-secret=solo-para-pruebas-automatizadas-0123456789abcdef",
        "agroruta.security.bootstrap-admin-username=admin.test",
        "agroruta.security.bootstrap-admin-password=Admin-Test-2026" })
class OversightFlowTest {

    private static final String P = "OVRFRUIT";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private ResultActions call(HttpMethod method, String path, String token, String body) throws Exception {
        MockHttpServletRequestBuilder req = method == HttpMethod.GET ? get(path) : post(path);
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(req);
    }

    private ResultActions get_(String path, String token) throws Exception {
        return call(HttpMethod.GET, path, token, null);
    }

    private static String body(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String ok(String path, String token) throws Exception {
        return body(get_(path, token).andExpect(status().isOk()));
    }

    private String login(String user, String password) throws Exception {
        return JsonPath.read(body(call(HttpMethod.POST, "/api/v1/auth/login", null,
                "{\"username\":\"" + user + "\",\"password\":\"" + password + "\"}").andExpect(status().isOk())), "$.accessToken");
    }

    private String create(String path, String token, String json) throws Exception {
        return JsonPath.read(body(call(HttpMethod.POST, path, token, json).andExpect(status().isCreated())), "$.id");
    }

    private String[] operator(String admin, String name, String type, String username) throws Exception {
        String pid = create("/api/v1/participants", admin, "{\"displayName\":\"" + name + "\",\"participantType\":\"" + type + "\"}");
        create("/api/v1/users", admin, "{\"username\":\"" + username + "\",\"password\":\"Clave-Segura-1\",\"role\":\"OPERATOR\",\"participantId\":\"" + pid + "\"}");
        return new String[] { pid, login(username, "Clave-Segura-1") };
    }

    @Test
    void dashboardDirectoryTraceabilityExportAndRetention() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("America/Lima"));
        String admin = login("admin.test", "Admin-Test-2026");
        String[] producer = operator(admin, "Productor Ñandú Ovr", "PRODUCER", "productor.ovr");
        String[] buyer = operator(admin, "Acopio Ovr, SAC", "INTERMEDIARY", "acopio.ovr");
        String[] carrier = operator(admin, "Transportes Ovr", "CARRIER", "transporte.ovr");
        create("/api/v1/users", admin, "{\"username\":\"fiscal.ovr\",\"password\":\"Clave-Segura-1\",\"role\":\"REGULATOR\"}");
        String regulator = login("fiscal.ovr", "Clave-Segura-1");

        // --- Datos reales del flujo: lote -> oferta -> acuerdo -> transporte con GPS -> entrega ---
        String lotJson = body(call(HttpMethod.POST, "/api/v1/lots", producer[1], "{\"productType\":\"" + P + "\",\"quantity\":1000,\"unit\":\"KG\","
                + "\"productionLocation\":{\"description\":\"Lurín, Lima\",\"latitude\":-12.27,\"longitude\":-76.87},"
                + "\"producerName\":\"Productor Ñandú Ovr\",\"harvestDate\":\"" + today + "\"}").andExpect(status().isCreated()));
        String lot = JsonPath.read(lotJson, "$.id");
        String lotCode = JsonPath.read(lotJson, "$.code");
        String offerBody = "{\"sellerParticipantId\":\"" + producer[0] + "\",\"actingCapability\":\"PRODUCER\",\"productType\":\"" + P + "\","
                + "\"quantity\":%d,\"unit\":\"KG\",\"priceMode\":\"NEGOTIABLE\",\"unitPrice\":5.5,\"currency\":\"PEN\",\"items\":[{\"lotId\":\"" + lot
                + "\",\"quantity\":%d,\"unit\":\"KG\"}],\"pickupLocation\":{\"description\":\"Lurín, Lima\",\"latitude\":-12.27,\"longitude\":-76.87},"
                + "\"availableFrom\":\"" + today + "\"}";
        String offer = create("/api/v1/offers", producer[1], offerBody.formatted(600, 600));
        String offer2 = create("/api/v1/offers", producer[1], offerBody.formatted(100, 100));
        create("/api/v1/purchase-requests", buyer[1], "{\"buyerParticipantId\":\"" + buyer[0] + "\",\"actingCapability\":\"BUYER\",\"productType\":\""
                + P + "\",\"requestedQuantity\":300,\"unit\":\"KG\",\"deliveryLocation\":{\"description\":\"Chorrillos, Lima\"},"
                + "\"requiredAt\":\"" + today.plusDays(3) + "\",\"targetPrice\":5,\"currency\":\"PEN\"}");
        String neg = create("/api/v1/product-listings/" + offer + "/negotiations", buyer[1],
                "{\"participantId\":\"" + buyer[0] + "\",\"actingCapability\":\"BUYER\",\"quantity\":600,\"unit\":\"KG\",\"unitPrice\":5.5,\"currency\":\"PEN\"}");
        String commercial = JsonPath.read(body(call(HttpMethod.POST, "/api/v1/negotiations/" + neg + "/accept", producer[1],
                "{\"participantId\":\"" + producer[0] + "\"}").andExpect(status().isOk())), "$.commercialAgreement.id");
        // Negociacion rechazada y publicacion cerrada sin acuerdos (datos eliminables)
        String neg2 = create("/api/v1/product-listings/" + offer2 + "/negotiations", buyer[1],
                "{\"participantId\":\"" + buyer[0] + "\",\"actingCapability\":\"BUYER\",\"quantity\":100,\"unit\":\"KG\",\"unitPrice\":4,\"currency\":\"PEN\"}");
        call(HttpMethod.POST, "/api/v1/negotiations/" + neg2 + "/reject", producer[1], "{\"participantId\":\"" + producer[0] + "\"}")
                .andExpect(status().isOk());
        call(HttpMethod.POST, "/api/v1/product-listings/" + offer2 + "/close", producer[1], "{\"participantId\":\"" + producer[0] + "\"}")
                .andExpect(status().isOk());

        String treq = create("/api/v1/transport-requests", buyer[1], "{\"requesterParticipantId\":\"" + buyer[0] + "\",\"actingCapability\":\"BUYER\","
                + "\"cargoDescription\":\"Fruta 600 kg\",\"quantity\":600,\"unit\":\"KG\",\"pickupLocation\":{\"description\":\"Lurín, Lima\"},"
                + "\"deliveryLocation\":{\"description\":\"Chorrillos, Lima\"},\"requiredDate\":\"" + today.plusDays(1) + "\","
                + "\"refrigerationRequired\":false,\"relatedCommercialAgreementId\":\"" + commercial + "\"}");
        String tneg = create("/api/v1/transport-listings/" + treq + "/negotiations", carrier[1], "{\"participantId\":\"" + carrier[0]
                + "\",\"actingCapability\":\"CARRIER\",\"quantity\":600,\"unit\":\"KG\",\"unitPrice\":300,\"pricingBasis\":\"FLAT\",\"currency\":\"PEN\"}");
        String la = JsonPath.read(body(call(HttpMethod.POST, "/api/v1/negotiations/" + tneg + "/accept", buyer[1],
                "{\"participantId\":\"" + buyer[0] + "\"}").andExpect(status().isOk())), "$.logisticsAgreement.id");
        String op = create("/api/v1/logistics-agreements/" + la + "/transport-operations", carrier[1],
                "{\"participantId\":\"" + carrier[0] + "\",\"trackingIntervalMinutes\":10}");
        String pid = "{\"participantId\":\"" + carrier[0] + "\"}";
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/assign", carrier[1], "{\"participantId\":\"" + carrier[0]
                + "\",\"vehicle\":{\"plate\":\"OVR-123\",\"vehicleType\":\"TRUCK\"}}").andExpect(status().isOk());
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/prepare", carrier[1], pid).andExpect(status().isOk());
        String started = JsonPath.read(body(call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/start", carrier[1], pid)
                .andExpect(status().isOk())), "$.startedAt");
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/tracking-points", carrier[1],
                "{\"points\":[{\"clientPointId\":\"" + UUID.randomUUID() + "\",\"latitude\":-12.21,\"longitude\":-76.95,\"capturedAt\":\""
                        + Instant.parse(started).plusMillis(500) + "\",\"gpsAccuracyMeters\":8,\"source\":\"DEVICE_GPS\"}]}")
                .andExpect(status().isOk());
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/arrive", carrier[1], pid).andExpect(status().isOk());
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/delivery", buyer[1], "{\"receiverParticipantId\":\"" + buyer[0]
                + "\",\"actingCapability\":\"BUYER\",\"receptionStatus\":\"ACCEPTED\",\"lots\":[{\"lotId\":\"" + lot + "\",\"deliveredQuantity\":600}]}")
                .andExpect(status().isCreated());
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/complete", carrier[1], pid).andExpect(status().isOk());

        // --- Permisos: el operador no accede a la supervision; el fiscalizador no gestiona datos ---
        get_("/api/v1/oversight/dashboard", producer[1]).andExpect(status().isForbidden());
        get_("/api/v1/oversight/lots", null).andExpect(status().isUnauthorized());
        get_("/api/v1/admin/audit-log", regulator).andExpect(status().isForbidden());
        call(HttpMethod.POST, "/api/v1/admin/data-retention/purge", regulator,
                "{\"before\":\"2021-01-01\",\"expectedTotal\":0,\"confirm\":true}").andExpect(status().isForbidden());

        // --- Panel (filtrado por producto: conteos exactos) ---
        String d = ok("/api/v1/oversight/dashboard?productType=" + P, admin);
        assertThat((Integer) JsonPath.read(d, "$.market.offersSold")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(d, "$.market.offersClosed")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(d, "$.market.needsActive")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(d, "$.market.offersPublishedInPeriod")).isEqualTo(2);
        assertThat((Integer) JsonPath.read(d, "$.lots.originalLots")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(d, "$.lots.originalsByStage.DELIVERED")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(d, "$.negotiations.accepted")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(d, "$.negotiations.rejected")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(d, "$.transport.completed")).isEqualTo(1);
        assertThat((String) JsonPath.read(d, "$.granularity")).isEqualTo("DAY");
        List<Integer> offersPerDay = JsonPath.read(d, "$.series[*].offersPublished");
        assertThat(offersPerDay).hasSize(30);
        assertThat(offersPerDay.stream().mapToInt(Integer::intValue).sum()).isEqualTo(2);
        assertThat((Integer) JsonPath.read(d, "$.participants.producers")).isGreaterThanOrEqualTo(1);
        get_("/api/v1/oversight/dashboard?from=2026-12-01&to=2026-01-01", admin).andExpect(status().isBadRequest());
        assertThat(ok("/api/v1/oversight/product-types", regulator)).contains(P);

        // --- Publicaciones: filtros, antiguedad y recorte de precios ---
        String offers = ok("/api/v1/oversight/listings?productType=" + P + "&listingType=OFFER", admin);
        assertThat((Integer) JsonPath.read(offers, "$.totalElements")).isEqualTo(2);
        assertThat((String) JsonPath.read(offers, "$.content[0].ageCategory")).isEqualTo("RECENT");
        assertThat(offers).contains("\"unitPrice\":5.5", lotCode, "Productor Ñandú Ovr");
        String offersReg = ok("/api/v1/oversight/listings?productType=" + P + "&listingType=OFFER", regulator);
        assertThat(offersReg).doesNotContain("\"unitPrice\":5.5").contains("\"unitPrice\":null");
        assertThat((Integer) JsonPath.read(ok("/api/v1/oversight/listings?productType=" + P + "&age=LT_24H", admin),
                "$.totalElements")).isEqualTo(3);
        assertThat((Integer) JsonPath.read(ok("/api/v1/oversight/listings?productType=" + P + "&age=GT_30", admin),
                "$.totalElements")).isZero();
        assertThat((Integer) JsonPath.read(ok("/api/v1/oversight/listings?productType=" + P + "&status=ACTIVE&q=chorrillos", admin),
                "$.totalElements")).isEqualTo(1);
        get_("/api/v1/oversight/listings?age=AYER", admin).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("age"));

        // --- Directorio de actores ---
        String prods = ok("/api/v1/oversight/participants?role=PRODUCER&q=" + "ñandú", regulator);
        assertThat((Integer) JsonPath.read(prods, "$.totalElements")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(prods, "$.content[0].stats.offersPublished")).isEqualTo(2);
        assertThat((Integer) JsonPath.read(prods, "$.content[0].stats.sales")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(prods, "$.content[0].stats.lotsRegistered")).isEqualTo(1);
        String carriers = ok("/api/v1/oversight/participants/" + carrier[0], admin);
        assertThat((Integer) JsonPath.read(carriers, "$.stats.transportsCompleted")).isEqualTo(1);
        assertThat((String) JsonPath.read(carriers, "$.role")).isEqualTo("CARRIER");
        assertThat(carriers).doesNotContain("phone", "email");

        // --- Historial general ---
        String act = ok("/api/v1/oversight/activity?productType=" + P + "&size=100", regulator);
        List<String> types = JsonPath.read(act, "$.content[*].type");
        assertThat(types).contains("LOT_REGISTERED", "OFFER_PUBLISHED", "NEED_PUBLISHED", "AGREEMENT_COMMERCIAL",
                "NEGOTIATION_REJECTED", "LISTING_CLOSED", "TRANSPORT_STARTED", "TRANSPORT_COMPLETED", "DELIVERY_RECORDED");
        String carrierActivity = ok("/api/v1/oversight/activity?participantId=" + carrier[0] + "&category=TRANSPORT", admin);
        assertThat(carrierActivity).contains("TRANSPORT_COMPLETED", "Completó transporte");
        String summary = ok("/api/v1/oversight/activity/summary?productType=" + P, admin);
        assertThat((Integer) JsonPath.read(summary, "$.byCategory.MARKET")).isGreaterThanOrEqualTo(3);

        // --- Lotes y trazabilidad (fiscalizador) ---
        String found = ok("/api/v1/oversight/lots?q=" + lotCode, regulator);
        assertThat((Integer) JsonPath.read(found, "$.totalElements")).isEqualTo(1);
        assertThat((String) JsonPath.read(found, "$.content[0].stage")).isEqualTo("DELIVERED");
        assertThat((Integer) JsonPath.read(ok("/api/v1/oversight/lots?productType=" + P + "&stage=IN_TRANSPORT", admin),
                "$.totalElements")).isZero();
        ok("/api/v1/oversight/lots/by-code/" + lotCode.toLowerCase(), regulator);
        get_("/api/v1/oversight/lots/by-code/LOT-1999-999999", regulator).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LOT_NOT_FOUND"));
        String trace = ok("/api/v1/oversight/lots/" + lot + "/traceability", regulator);
        assertThat((String) JsonPath.read(trace, "$.origin.producerName")).isEqualTo("Productor Ñandú Ovr");
        assertThat((String) JsonPath.read(trace, "$.origin.registrantName")).isEqualTo("Productor Ñandú Ovr");
        assertThat((Double) JsonPath.read(trace, "$.origin.location.latitude")).isEqualTo(-12.27);
        assertThat((String) JsonPath.read(trace, "$.transports[0].carrierName")).isEqualTo("Transportes Ovr");
        assertThat((String) JsonPath.read(trace, "$.transports[0].delivery.receiverName")).isEqualTo("Acopio Ovr, SAC");
        assertThat((List<?>) JsonPath.read(trace, "$.transports[0].trackingPoints")).hasSize(1);
        assertThat((String) JsonPath.read(trace, "$.agreements[0].buyerName")).isEqualTo("Acopio Ovr, SAC");
        assertThat(trace).contains("\"totalAmount\":null").doesNotContain("\"totalAmount\":3300");
        List<String> steps = JsonPath.read(trace, "$.timeline[*].eventType");
        assertThat(steps).contains("LOT_REGISTERED", "SALE_AGREED", "DISPATCHED", "DELIVERED");
        List<String> carriersInTimeline = JsonPath.read(trace, "$.timeline[?(@.eventType == 'DISPATCHED')].counterpartName");
        assertThat(carriersInTimeline).containsOnly("Transportes Ovr");
        assertThat(ok("/api/v1/oversight/lots/" + lot + "/traceability", admin)).contains("\"totalAmount\":3300");
        get_("/api/v1/oversight/lots/" + UUID.randomUUID() + "/traceability", admin).andExpect(status().isNotFound());
        String map = ok("/api/v1/oversight/map?kind=LOT_ORIGIN&productType=" + P, regulator);
        assertThat((List<?>) JsonPath.read(map, "$")).hasSize(1);

        // --- Exportacion CSV con los mismos filtros, UTF-8 y recorte por rol ---
        MvcResult csv = get_("/api/v1/oversight/export/listings?productType=" + P + "&listingType=OFFER", admin)
                .andExpect(status().isOk()).andReturn();
        assertThat(csv.getResponse().getContentType()).startsWith("text/csv");
        assertThat(csv.getResponse().getHeader("Content-Disposition")).contains("attachment", ".csv");
        byte[] bytes = csv.getResponse().getContentAsByteArray();
        assertThat(bytes[0] & 0xFF).isEqualTo(0xEF); // BOM UTF-8
        String text = new String(bytes, StandardCharsets.UTF_8).substring(1);
        String[] lines = text.split("\r\n");
        assertThat(lines).hasSize(3); // cabecera + 2 ofertas del filtro
        assertThat(lines[0]).startsWith("id,tipo,producto").contains("precio_unitario");
        assertThat(text).contains("Productor Ñandú Ovr", "\"Lurín, Lima\"");
        String regCsv = new String(get_("/api/v1/oversight/export/listings?productType=" + P, regulator).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(regCsv.lines().findFirst().orElse("")).doesNotContain("precio_unitario").contains("participante");
        assertThat(regCsv).doesNotContain(",5.5,");
        String traceCsv = new String(get_("/api/v1/oversight/export/lots/" + lot + "/traceability", regulator)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(traceCsv).contains("DISPATCHED", lotCode);
        get_("/api/v1/oversight/export/listings?status=VENDIDO", admin).andExpect(status().isBadRequest());
        String audit = ok("/api/v1/admin/audit-log?action=EXPORT&size=100", admin);
        assertThat(audit).contains("dataset=listings", "productType=" + P, "fiscal.ovr", "dataset=traceability");
        assertThat(ok("/api/v1/admin/audit-log?action=USER_CREATED&size=100", admin)).contains("fiscal.ovr");

        // --- Gestion de datos antiguos ---
        // Se envejecen los registros eliminables de esta prueba (simula su antiguedad).
        jdbc.update("UPDATE negotiations SET closed_at = ? WHERE id = ?", java.sql.Timestamp.from(Instant.parse("2020-03-01T12:00:00Z")),
                UUID.fromString(neg2));
        jdbc.update("UPDATE product_listings SET closed_at = ? WHERE id = ?", java.sql.Timestamp.from(Instant.parse("2020-03-01T12:00:00Z")),
                UUID.fromString(offer2));
        get_("/api/v1/admin/data-retention/preview?before=" + today, admin).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("before"));
        String preview = ok("/api/v1/admin/data-retention/preview?before=2021-01-01", admin);
        assertThat((Integer) JsonPath.read(preview, "$.total")).isEqualTo(2);
        List<Integer> endedCount = JsonPath.read(preview, "$.deletable[?(@.key == 'ENDED_NEGOTIATIONS')].count");
        assertThat(endedCount).containsExactly(1);
        assertThat(preview).contains("\"key\":\"LOTS\"", "\"deletable\":false");
        // Solo publicaciones, sin incluir negociaciones: la publicacion aun tiene una negociacion -> no se elimina
        assertThat((Integer) JsonPath.read(ok("/api/v1/admin/data-retention/preview?before=2021-01-01&categories=CLOSED_PRODUCT_LISTINGS", admin),
                "$.total")).isZero();
        call(HttpMethod.POST, "/api/v1/admin/data-retention/purge", admin, "{\"before\":\"2021-01-01\",\"expectedTotal\":2,\"confirm\":false}")
                .andExpect(status().isBadRequest());
        call(HttpMethod.POST, "/api/v1/admin/data-retention/purge", admin, "{\"before\":\"2021-01-01\",\"expectedTotal\":5,\"confirm\":true}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RETENTION_PREVIEW_CHANGED"));
        String purged = body(call(HttpMethod.POST, "/api/v1/admin/data-retention/purge", admin,
                "{\"before\":\"2021-01-01\",\"expectedTotal\":2,\"confirm\":true}").andExpect(status().isOk()));
        assertThat((Integer) JsonPath.read(purged, "$.deleted.ENDED_NEGOTIATIONS")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(purged, "$.deleted.CLOSED_PRODUCT_LISTINGS")).isEqualTo(1);
        assertThat((Integer) JsonPath.read(ok("/api/v1/admin/data-retention/preview?before=2021-01-01", admin), "$.total")).isZero();
        get_("/api/v1/product-listings/" + offer2, admin).andReturn(); // sin error de servidor
        // La trazabilidad del lote no se vio afectada
        String after = ok("/api/v1/oversight/lots/" + lot + "/traceability", regulator);
        assertThat((List<?>) JsonPath.read(after, "$.timeline")).hasSameSizeAs((List<?>) JsonPath.read(trace, "$.timeline"));
        assertThat((Integer) JsonPath.read(ok("/api/v1/oversight/listings?productType=" + P + "&listingType=OFFER", admin),
                "$.totalElements")).isEqualTo(1);
        assertThat(ok("/api/v1/admin/audit-log?action=DATA_PURGE", admin)).contains("admin.test", "deleted=");
    }
}
