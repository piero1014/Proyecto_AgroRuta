package site.clikplus.App_AgroRuta.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

/**
 * Sprint 5 (ADR-042/043) con la seguridad ACTIVA: login, matriz de roles, vinculo de identidad, lecturas privadas,
 * reglas que dependen de la identidad (lote, GPS, entrega), cuenta deshabilitada y reporte agregado.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "agroruta.security.enabled=true",
        "agroruta.security.jwt-secret=solo-para-pruebas-automatizadas-0123456789abcdef",
        "agroruta.security.bootstrap-admin-username=admin.test",
        "agroruta.security.bootstrap-admin-password=Admin-Test-2026" })
class SecurityFlowTest {

    @Autowired
    private MockMvc mvc;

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

    private String body(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    private String login(String user, String password) throws Exception {
        return JsonPath.read(body(call(HttpMethod.POST, "/api/v1/auth/login", null,
                "{\"username\":\"" + user + "\",\"password\":\"" + password + "\"}").andExpect(status().isOk())), "$.accessToken");
    }

    private String create(String path, String token, String json) throws Exception {
        return JsonPath.read(body(call(HttpMethod.POST, path, token, json).andExpect(status().isCreated())), "$.id");
    }

    /** Crea participante + cuenta OPERATOR y devuelve [participantId, token]. */
    private String[] operator(String admin, String name, String type, String username) throws Exception {
        String pid = create("/api/v1/participants", admin, "{\"displayName\":\"" + name + "\",\"participantType\":\"" + type + "\"}");
        create("/api/v1/users", admin, "{\"username\":\"" + username + "\",\"password\":\"Clave-Segura-1\",\"role\":\"OPERATOR\",\"participantId\":\"" + pid + "\"}");
        return new String[] { pid, login(username, "Clave-Segura-1") };
    }

    @Test
    void authenticationRolesIdentityAndReports() throws Exception {
        String today = LocalDate.now(ZoneId.of("America/Lima")).toString();

        // --- Autenticacion ---
        call(HttpMethod.GET, "/api/v1/lots", null, null).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        call(HttpMethod.GET, "/api/v1/lots", "token-invalido", null).andExpect(status().isUnauthorized());
        call(HttpMethod.POST, "/api/v1/auth/login", null, "{\"username\":\"admin.test\",\"password\":\"incorrecta\"}")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        call(HttpMethod.POST, "/api/v1/auth/login", null, "{\"username\":\"no.existe\",\"password\":\"incorrecta\"}")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        String admin = login("ADMIN.test", "Admin-Test-2026"); // usuario sin distinguir mayusculas
        call(HttpMethod.GET, "/api/v1/auth/me", admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN")).andExpect(jsonPath("$.participantId").doesNotExist());

        // --- Cuentas (ADMIN) ---
        String[] producer = operator(admin, "Productores Seguros", "PRODUCER", "productor.s5");
        String[] buyer = operator(admin, "Acopio Seguro", "INTERMEDIARY", "comprador.s5");
        String[] carrier = operator(admin, "Transportes Seguros", "CARRIER", "transporte.s5");
        create("/api/v1/users", admin, "{\"username\":\"regulador.s5\",\"password\":\"Clave-Segura-1\",\"role\":\"REGULATOR\"}");
        String regulator = login("regulador.s5", "Clave-Segura-1");
        call(HttpMethod.POST, "/api/v1/users", admin, "{\"username\":\"productor.s5\",\"password\":\"Clave-Segura-1\",\"role\":\"REGULATOR\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));
        call(HttpMethod.POST, "/api/v1/users", admin, "{\"username\":\"sinpid\",\"password\":\"Clave-Segura-1\",\"role\":\"OPERATOR\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("participantId"));
        call(HttpMethod.POST, "/api/v1/users", admin, "{\"username\":\"corta\",\"password\":\"123\",\"role\":\"REGULATOR\"}")
                .andExpect(status().isBadRequest());
        String me = body(call(HttpMethod.GET, "/api/v1/auth/me", producer[1], null).andExpect(status().isOk()));
        assertThat((String) JsonPath.read(me, "$.participantId")).isEqualTo(producer[0]);
        assertThat(me).doesNotContain("password");

        // --- Matriz de roles ---
        call(HttpMethod.GET, "/api/v1/lots", regulator, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_ROLE"));
        call(HttpMethod.GET, "/api/v1/users", producer[1], null).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/v1/reports/summary", producer[1], null).andExpect(status().isForbidden());
        call(HttpMethod.POST, "/api/v1/participants", producer[1], "{\"displayName\":\"x\",\"participantType\":\"PRODUCER\"}")
                .andExpect(status().isForbidden());
        String lotBody = "{\"productType\":\"AVOCADO\",\"variety\":\"HASS\",\"quantity\":1000,\"unit\":\"KG\","
                + "\"productionLocation\":{\"description\":\"Huaral, Lima\"},\"producerName\":\"Productores Seguros\",\"harvestDate\":\"" + today + "\"}";
        call(HttpMethod.POST, "/api/v1/lots", admin, lotBody).andExpect(status().isForbidden()); // el ADMIN no opera
        call(HttpMethod.POST, "/api/v1/lots", regulator, lotBody).andExpect(status().isForbidden());

        // --- Reglas de negocio que dependen de la identidad ---
        call(HttpMethod.POST, "/api/v1/lots", carrier[1], lotBody).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("LOT_REGISTRATION_NOT_ALLOWED"));
        String lotJson = body(call(HttpMethod.POST, "/api/v1/lots", producer[1], lotBody).andExpect(status().isCreated()));
        String lot = JsonPath.read(lotJson, "$.id");
        assertThat((String) JsonPath.read(lotJson, "$.registeredByParticipantId")).isEqualTo(producer[0]);
        call(HttpMethod.GET, "/api/v1/lots/" + lot, admin, null).andExpect(status().isOk());
        String token = ((String) JsonPath.read(lotJson, "$.publicTraceabilityUrl")).replaceAll(".*/", "");
        call(HttpMethod.GET, "/api/v1/public/traceability/" + token, null, null).andExpect(status().isOk()); // publico

        // Vinculo de identidad: no se puede publicar en nombre de otro
        String offerAs = "{\"sellerParticipantId\":\"%s\",\"actingCapability\":\"PRODUCER\",\"productType\":\"AVOCADO\",\"quantity\":600,\"unit\":\"KG\","
                + "\"priceMode\":\"NEGOTIABLE\",\"unitPrice\":5,\"currency\":\"PEN\",\"items\":[{\"lotId\":\"" + lot + "\",\"quantity\":600,\"unit\":\"KG\"}],"
                + "\"pickupLocation\":{\"description\":\"Huaral, Lima\"},\"availableFrom\":\"" + today + "\"}";
        call(HttpMethod.POST, "/api/v1/offers", buyer[1], offerAs.formatted(producer[0])).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("IDENTITY_MISMATCH"));
        String offer = create("/api/v1/offers", producer[1], offerAs.formatted(producer[0]));
        String neg = create("/api/v1/product-listings/" + offer + "/negotiations", buyer[1],
                "{\"participantId\":\"" + buyer[0] + "\",\"actingCapability\":\"BUYER\",\"quantity\":600,\"unit\":\"KG\",\"unitPrice\":5,\"currency\":\"PEN\"}");
        call(HttpMethod.POST, "/api/v1/negotiations/" + neg + "/accept", buyer[1], "{\"participantId\":\"" + producer[0] + "\"}")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("IDENTITY_MISMATCH"));
        String commercial = JsonPath.read(body(call(HttpMethod.POST, "/api/v1/negotiations/" + neg + "/accept", producer[1],
                "{\"participantId\":\"" + producer[0] + "\"}").andExpect(status().isOk())), "$.commercialAgreement.id");

        // Lecturas privadas
        call(HttpMethod.GET, "/api/v1/negotiations/" + neg, carrier[1], null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_A_PARTY"));
        call(HttpMethod.GET, "/api/v1/negotiations/" + neg, buyer[1], null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/v1/negotiations/" + neg, admin, null).andExpect(status().isOk());
        call(HttpMethod.GET, "/api/v1/commercial-agreements/" + commercial, carrier[1], null).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/v1/negotiations", carrier[1], null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PARTICIPANT_SCOPE_REQUIRED"));
        call(HttpMethod.GET, "/api/v1/negotiations?participantId=" + buyer[0], carrier[1], null).andExpect(status().isForbidden());
        call(HttpMethod.GET, "/api/v1/negotiations?participantId=" + buyer[0], buyer[1], null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        call(HttpMethod.GET, "/api/v1/offers", carrier[1], null).andExpect(status().isOk()); // el mercado es visible

        // Transporte: solicitud del comprador, cotizacion del transportista, aceptacion
        String treq = create("/api/v1/transport-requests", buyer[1], "{\"requesterParticipantId\":\"" + buyer[0] + "\",\"actingCapability\":\"BUYER\","
                + "\"cargoDescription\":\"Palta 600 kg\",\"quantity\":600,\"unit\":\"KG\",\"pickupLocation\":{\"description\":\"Huaral, Lima\"},"
                + "\"deliveryLocation\":{\"description\":\"Lima\"},\"requiredDate\":\"" + LocalDate.parse(today).plusDays(1) + "\","
                + "\"refrigerationRequired\":true,\"relatedCommercialAgreementId\":\"" + commercial + "\"}");
        String tneg = create("/api/v1/transport-listings/" + treq + "/negotiations", carrier[1], "{\"participantId\":\"" + carrier[0]
                + "\",\"actingCapability\":\"CARRIER\",\"quantity\":600,\"unit\":\"KG\",\"unitPrice\":800,\"pricingBasis\":\"FLAT\",\"currency\":\"PEN\"}");
        String la = JsonPath.read(body(call(HttpMethod.POST, "/api/v1/negotiations/" + tneg + "/accept", buyer[1],
                "{\"participantId\":\"" + buyer[0] + "\"}").andExpect(status().isOk())), "$.logisticsAgreement.id");
        String op = create("/api/v1/logistics-agreements/" + la + "/transport-operations", carrier[1],
                "{\"participantId\":\"" + carrier[0] + "\",\"trackingIntervalMinutes\":10}");
        String pid = "{\"participantId\":\"" + carrier[0] + "\"}";
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/assign", carrier[1], "{\"participantId\":\"" + carrier[0]
                + "\",\"vehicle\":{\"plate\":\"SEG-123\",\"vehicleType\":\"TRUCK\"}}").andExpect(status().isOk());
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/prepare", carrier[1], pid).andExpect(status().isOk());
        String started = JsonPath.read(body(call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/start", carrier[1], pid)
                .andExpect(status().isOk())), "$.startedAt");
        String point = "{\"points\":[{\"clientPointId\":\"%s\",\"latitude\":-11.5,\"longitude\":-77.2,\"capturedAt\":\"%s\",\"gpsAccuracyMeters\":9,\"source\":\"DEVICE_GPS\"}]}";
        String at = Instant.parse(started).plusMillis(500).toString();
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/tracking-points", buyer[1],
                point.formatted(java.util.UUID.randomUUID(), at)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_TRANSPORT_CARRIER"));
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/tracking-points", carrier[1],
                point.formatted(java.util.UUID.randomUUID(), at)).andExpect(status().isOk()).andExpect(jsonPath("$.accepted").value(1));
        call(HttpMethod.GET, "/api/v1/transport-operations/" + op + "/tracking-points", buyer[1], null).andExpect(status().isOk()); // comprador vinculado
        call(HttpMethod.GET, "/api/v1/transport-operations/" + op + "/tracking-points", producer[1], null).andExpect(status().isOk()); // vendedor vinculado
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/arrive", carrier[1], pid).andExpect(status().isOk());
        String delivery = "{\"receiverParticipantId\":\"" + buyer[0] + "\",\"actingCapability\":\"BUYER\",\"receptionStatus\":\"ACCEPTED\","
                + "\"lots\":[{\"lotId\":\"" + lot + "\",\"deliveredQuantity\":600}]}";
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/delivery", carrier[1], delivery).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("IDENTITY_MISMATCH")); // el transportista no confirma por el receptor
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/delivery", buyer[1], delivery).andExpect(status().isCreated());
        call(HttpMethod.POST, "/api/v1/transport-operations/" + op + "/complete", carrier[1], pid).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // --- Reporte agregado (regulador): solo totales, sin nombres ni identificadores ---
        String report = body(call(HttpMethod.GET, "/api/v1/reports/summary", regulator, null).andExpect(status().isOk()));
        assertThat((Integer) JsonPath.read(report, "$.lots.originalLots")).isGreaterThanOrEqualTo(1);
        assertThat((Integer) JsonPath.read(report, "$.transport.operationsByStatus.COMPLETED")).isGreaterThanOrEqualTo(1);
        assertThat((Integer) JsonPath.read(report, "$.transport.deliveriesByReceptionStatus.ACCEPTED")).isGreaterThanOrEqualTo(1);
        assertThat((Integer) JsonPath.read(report, "$.transport.tracking.points")).isGreaterThanOrEqualTo(1);
        assertThat(report).doesNotContain("Productores Seguros", "Acopio Seguro", "SEG-123", lot, producer[0], "unitPrice", "-11.5");
        call(HttpMethod.GET, "/api/v1/reports/summary?from=2030-01-01T00:00:00Z&to=2020-01-01T00:00:00Z", regulator, null)
                .andExpect(status().isBadRequest());
        String empty = body(call(HttpMethod.GET, "/api/v1/reports/summary?from=2001-01-01T00:00:00Z&to=2001-02-01T00:00:00Z", admin, null)
                .andExpect(status().isOk()));
        assertThat((Integer) JsonPath.read(empty, "$.lots.originalLots")).isZero();

        // --- Cuenta deshabilitada: su token deja de servir ---
        String carrierUser = JsonPath.read(body(call(HttpMethod.GET, "/api/v1/auth/me", carrier[1], null)), "$.id");
        call(HttpMethod.POST, "/api/v1/users/" + carrierUser + "/status", admin, "{\"status\":\"DISABLED\"}").andExpect(status().isOk());
        call(HttpMethod.GET, "/api/v1/offers", carrier[1], null).andExpect(status().isUnauthorized());
        call(HttpMethod.POST, "/api/v1/auth/login", null, "{\"username\":\"transporte.s5\",\"password\":\"Clave-Segura-1\"}")
                .andExpect(status().isUnauthorized());
        String adminId = JsonPath.read(body(call(HttpMethod.GET, "/api/v1/auth/me", admin, null)), "$.id");
        call(HttpMethod.POST, "/api/v1/users/" + adminId + "/status", admin, "{\"status\":\"DISABLED\"}").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CANNOT_DISABLE_SELF"));
    }
}
