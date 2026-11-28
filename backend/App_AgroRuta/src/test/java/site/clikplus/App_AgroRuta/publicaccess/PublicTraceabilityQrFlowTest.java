package site.clikplus.App_AgroRuta.publicaccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import site.clikplus.App_AgroRuta.publicaccess.domain.PublicLotToken;
import site.clikplus.App_AgroRuta.publicaccess.domain.PublicTokenStatus;
import site.clikplus.App_AgroRuta.publicaccess.repository.PublicLotTokenRepository;
import site.clikplus.App_AgroRuta.publicaccess.service.PublicTraceabilityService;

/**
 * Sprint 9 (ADR-050): ficha publica del QR con datos derivados. Token valido, invalido y revocado; datos
 * incompletos sin inventar nada; privacidad; numero de consultas SQL acotado e independiente del volumen; cache.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PublicTraceabilityQrFlowTest.CountingConfig.class)
@TestPropertySource(properties = { "agroruta.public-traceability.cache-seconds=60",
        "agroruta.public-traceability.web-page-url=http://web.test/traceability" })
class PublicTraceabilityQrFlowTest {

    /** Cuenta las sentencias SQL preparadas o creadas a traves del DataSource. */
    static final AtomicInteger STATEMENTS = new AtomicInteger();

    @TestConfiguration
    static class CountingConfig {
        @Bean
        static BeanPostProcessor countingDataSource() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String name) {
                    if (!(bean instanceof DataSource ds) || bean instanceof DelegatingDataSource) {
                        return bean;
                    }
                    return new DelegatingDataSource(ds) {
                        @Override
                        public Connection getConnection() throws java.sql.SQLException {
                            Connection c = super.getConnection();
                            return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                                    new Class<?>[] { Connection.class }, (p, m, args) -> {
                                        if (m.getName().equals("prepareStatement") || m.getName().equals("createStatement")
                                                || m.getName().equals("prepareCall")) {
                                            STATEMENTS.incrementAndGet();
                                        }
                                        try {
                                            return m.invoke(c, args);
                                        } catch (java.lang.reflect.InvocationTargetException e) {
                                            throw e.getCause();
                                        }
                                    });
                        }
                    };
                }
            };
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private PublicLotTokenRepository tokens;
    @Autowired
    private PublicTraceabilityService publicService;

    private ResultActions postJson(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String create(String path, String body) throws Exception {
        return JsonPath.read(postJson(path, body).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8), "$.id");
    }

    private String pub(String token) throws Exception {
        return mvc.perform(get("/api/v1/public/traceability/" + token)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private int countPublicQueries(String token) throws Exception {
        publicService.evict(token);
        STATEMENTS.set(0);
        pub(token);
        return STATEMENTS.get();
    }

    private static String token(String lotJson) {
        return ((String) JsonPath.read(lotJson, "$.publicTraceabilityUrl")).replaceAll(".*/", "");
    }

    private String points(int n, Instant from, double lat) {
        StringBuilder sb = new StringBuilder("{\"points\":[");
        for (int i = 0; i < n; i++) {
            sb.append(i == 0 ? "" : ",").append("{\"clientPointId\":\"").append(UUID.randomUUID())
                    .append("\",\"latitude\":").append(lat - i * 0.001).append(",\"longitude\":-76.9513,\"capturedAt\":\"")
                    .append(from.plusMillis(i * 5L)).append("\",\"gpsAccuracyMeters\":8,\"source\":\"DEVICE_GPS\"}");
        }
        return sb.append("]}").toString();
    }

    @Test
    void publicQrTraceability() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("America/Lima"));
        String producer = create("/api/v1/participants", "{\"displayName\":\"Fundo Público SAC\",\"participantType\":\"PRODUCER\"}");
        String buyer = create("/api/v1/participants", "{\"displayName\":\"Acopio Privado Pub\",\"participantType\":\"INTERMEDIARY\"}");
        String carrier = create("/api/v1/participants", "{\"displayName\":\"Transportes Privados Pub\",\"participantType\":\"CARRIER\"}");

        String lotJson = postJson("/api/v1/lots", "{\"productType\":\"BANANA\",\"quantity\":500,\"unit\":\"KG\","
                + "\"productionLocation\":{\"description\":\"Lurín, Lima\",\"latitude\":-12.274561,\"longitude\":-76.870123},"
                + "\"producerName\":\"Fundo Público SAC\",\"harvestDate\":\"" + today.minusDays(2) + "\",\"registeredByParticipantId\":\""
                + producer + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String lot = JsonPath.read(lotJson, "$.id");
        String token = token(lotJson);
        assertThat(token).hasSize(43).matches("^[A-Za-z0-9_-]+$");

        // --- Recien registrado: sin mercado, sin transporte, sin ambiente (nada inventado) ---
        String fresh = pub(token);
        assertThat((String) JsonPath.read(fresh, "$.status.code")).isEqualTo("REGISTERED");
        assertThat((Object) JsonPath.read(fresh, "$.marketAge")).isNull();
        assertThat((List<?>) JsonPath.read(fresh, "$.route.legs")).isEmpty();
        assertThat((List<?>) JsonPath.read(fresh, "$.environment")).isEmpty();
        assertThat((String) JsonPath.read(fresh, "$.conditionEstimate.level")).isEqualTo("RECENT");
        assertThat((String) JsonPath.read(fresh, "$.conditionEstimate.confidence")).isEqualTo("MEDIUM");
        assertThat((Integer) JsonPath.read(fresh, "$.conditionEstimate.elapsedDays")).isEqualTo(2);
        assertThat((String) JsonPath.read(fresh, "$.conditionEstimate.disclaimer")).contains("No certifica inocuidad");
        assertThat((String) JsonPath.read(fresh, "$.events[0].title")).isEqualTo("Lote registrado");
        int baseline = countPublicQueries(token);

        // --- Mercado, acuerdo y transporte con GPS y ambiente ---
        String offer = create("/api/v1/offers", "{\"sellerParticipantId\":\"" + producer + "\",\"actingCapability\":\"PRODUCER\","
                + "\"productType\":\"BANANA\",\"quantity\":500,\"unit\":\"KG\",\"priceMode\":\"FIXED\",\"unitPrice\":7.77,\"currency\":\"PEN\","
                + "\"items\":[{\"lotId\":\"" + lot + "\",\"quantity\":500,\"unit\":\"KG\"}],\"pickupLocation\":{\"description\":\"Lurín\"},"
                + "\"availableFrom\":\"" + today + "\"}");
        String onMarket = pub(token); // en cache: todavia sin mercado
        publicService.evict(token);
        assertThat((Boolean) JsonPath.read(pub(token), "$.marketAge.onMarket")).isTrue();
        assertThat(onMarket).doesNotContain("7.77");
        String neg = create("/api/v1/product-listings/" + offer + "/negotiations", "{\"participantId\":\"" + buyer
                + "\",\"actingCapability\":\"BUYER\",\"quantity\":500,\"unit\":\"KG\",\"unitPrice\":7.77,\"currency\":\"PEN\"}");
        String commercial = JsonPath.read(postJson("/api/v1/negotiations/" + neg + "/accept", "{\"participantId\":\"" + producer + "\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.commercialAgreement.id");
        String treq = create("/api/v1/transport-requests", "{\"requesterParticipantId\":\"" + buyer + "\",\"actingCapability\":\"BUYER\","
                + "\"cargoDescription\":\"Banano 500 kg\",\"quantity\":500,\"unit\":\"KG\",\"pickupLocation\":{\"description\":\"Lurín\"},"
                + "\"deliveryLocation\":{\"description\":\"Chorrillos\"},\"requiredDate\":\"" + today.plusDays(1) + "\","
                + "\"refrigerationRequired\":false,\"relatedCommercialAgreementId\":\"" + commercial + "\"}");
        String tneg = create("/api/v1/transport-listings/" + treq + "/negotiations", "{\"participantId\":\"" + carrier
                + "\",\"actingCapability\":\"CARRIER\",\"quantity\":500,\"unit\":\"KG\",\"unitPrice\":250,\"pricingBasis\":\"FLAT\",\"currency\":\"PEN\"}");
        String la = JsonPath.read(postJson("/api/v1/negotiations/" + tneg + "/accept", "{\"participantId\":\"" + buyer + "\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.logisticsAgreement.id");
        String op = create("/api/v1/logistics-agreements/" + la + "/transport-operations",
                "{\"participantId\":\"" + carrier + "\",\"trackingIntervalMinutes\":10}");
        String pid = "{\"participantId\":\"" + carrier + "\"}";
        postJson("/api/v1/transport-operations/" + op + "/assign", "{\"participantId\":\"" + carrier
                + "\",\"vehicle\":{\"plate\":\"PUB-987\",\"vehicleType\":\"TRUCK\"},\"driverName\":\"Conductor Privado\"}").andExpect(status().isOk());
        postJson("/api/v1/transport-operations/" + op + "/prepare", pid).andExpect(status().isOk());
        Instant started = Instant.parse(JsonPath.read(postJson("/api/v1/transport-operations/" + op + "/start", pid)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.startedAt"));
        Thread.sleep(1200);
        postJson("/api/v1/transport-operations/" + op + "/tracking-points", points(3, started.plusMillis(10), -12.2134))
                .andExpect(status().isOk());
        postJson("/api/v1/transport-operations/" + op + "/environmental-observations", "{\"observations\":["
                + "{\"variable\":\"AIR_TEMPERATURE\",\"value\":6.5,\"unit\":\"CELSIUS\",\"scope\":\"CARGO_COMPARTMENT\",\"sourceType\":\"PHYSICAL_SENSOR\","
                + "\"sensorReference\":\"LOGGER-PRIV\",\"capturedAt\":\"" + started.plusMillis(20) + "\"},"
                + "{\"variable\":\"AIR_TEMPERATURE\",\"value\":8.5,\"unit\":\"CELSIUS\",\"scope\":\"CARGO_COMPARTMENT\",\"sourceType\":\"PHYSICAL_SENSOR\","
                + "\"sensorReference\":\"LOGGER-PRIV\",\"capturedAt\":\"" + started.plusMillis(30) + "\"}]}").andExpect(status().isOk());

        // --- Rendimiento: el numero de consultas no crece con los puntos GPS ---
        int withFewPoints = countPublicQueries(token);
        postJson("/api/v1/transport-operations/" + op + "/tracking-points", points(120, started.plusMillis(40), -12.25))
                .andExpect(status().isOk());
        int withManyPoints = countPublicQueries(token);
        assertThat(withManyPoints).as("consultas con 123 puntos GPS").isEqualTo(withFewPoints);
        assertThat(withFewPoints).as("consultas por ficha publica").isLessThanOrEqualTo(baseline + 4).isLessThanOrEqualTo(15);
        STATEMENTS.set(0);
        pub(token); // acierto de cache: solo la verificacion del token
        assertThat(STATEMENTS.get()).as("consultas con la ficha en cache").isLessThanOrEqualTo(1);

        postJson("/api/v1/transport-operations/" + op + "/arrive", pid).andExpect(status().isOk());
        postJson("/api/v1/transport-operations/" + op + "/delivery", "{\"receiverParticipantId\":\"" + buyer
                + "\",\"actingCapability\":\"BUYER\",\"receptionStatus\":\"ACCEPTED\",\"lots\":[{\"lotId\":\"" + lot + "\",\"deliveredQuantity\":500}]}")
                .andExpect(status().isCreated());
        postJson("/api/v1/transport-operations/" + op + "/complete", pid).andExpect(status().isOk());

        // --- Ficha final ---
        publicService.evict(token);
        mvc.perform(get("/api/v1/public/traceability/" + token)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=30, public"));
        String body = pub(token);
        assertThat((String) JsonPath.read(body, "$.lotCode")).startsWith("LOT-");
        assertThat((String) JsonPath.read(body, "$.status.code")).isEqualTo("DELIVERED");
        assertThat((Boolean) JsonPath.read(body, "$.marketAge.onMarket")).isFalse();
        assertThat((Integer) JsonPath.read(body, "$.marketAge.days")).isZero();
        assertThat((Integer) JsonPath.read(body, "$.route.legs[0].registeredPoints")).isEqualTo(123);
        List<Double> lats = JsonPath.read(body, "$.route.legs[0].points[*].latitude");
        assertThat(lats).hasSizeLessThanOrEqualTo(40).isNotEmpty();
        assertThat(lats).allSatisfy(v -> assertThat(Math.round(v * 100) / 100.0).isEqualTo(v)); // 2 decimales
        assertThat((String) JsonPath.read(body, "$.route.legs[0].points[0].label")).isEqualTo("Primer punto registrado");
        assertThat((String) JsonPath.read(body, "$.route.legs[0].statusLabel")).isEqualTo("Entregado");
        assertThat((String) JsonPath.read(body, "$.route.legs[0].destinationDescription")).isEqualTo("Chorrillos");
        assertThat((Double) JsonPath.read(body, "$.environment[0].min")).isEqualTo(6.5);
        assertThat((Double) JsonPath.read(body, "$.environment[0].max")).isEqualTo(8.5);
        assertThat((String) JsonPath.read(body, "$.environment[0].interpretation")).contains("No representa la temperatura interna");
        List<String> factors = JsonPath.read(body, "$.conditionEstimate.factors");
        assertThat(factors).anyMatch(f -> f.startsWith("Cosechado hace 2 días"))
                .anyMatch(f -> f.contains("compartimento de carga registrada: 6.5–8.5 °C"));
        List<String> titles = JsonPath.read(body, "$.events[*].title");
        assertThat(titles).contains("Salida hacia el transporte", "Entrega en destino");
        // Privacidad: ni IDs internos, ni actores privados, ni precios, ni coordenadas de origen, ni sensor
        assertThat(body).doesNotContain(lot, producer, buyer, carrier, op, "Acopio Privado", "Transportes Privados",
                "PUB-987", "Conductor Privado", "7.77", ":250", "-12.274561", "-76.87", "LOGGER-PRIV",
                "unitPrice", "phone", "email", "document", "SALE_AGREED", "\"id\"");

        // --- Token invalido o inexistente: respuesta controlada ---
        mvc.perform(get("/api/v1/public/traceability/no-valido")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PUBLIC_TRACEABILITY_NOT_FOUND"));
        mvc.perform(get("/api/v1/public/traceability/" + "A".repeat(43))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PUBLIC_TRACEABILITY_NOT_FOUND"))
                .andExpect(jsonPath("$.trace").doesNotExist());
        // URL antigua del QR -> pagina web publica configurada
        mvc.perform(get("/lote/" + token)).andExpect(status().isFound())
                .andExpect(header().string("Location", "http://web.test/traceability/" + token));

        // --- Solo fecha de produccion: confianza BAJA; sin mercado, recorrido ni ambiente (nada inventado).
        // (INSUFFICIENT_DATA queda para registros sin fechas: la API ya exige cosecha o produccion.)
        String bare = postJson("/api/v1/lots", "{\"productType\":\"CACAO\",\"quantity\":10,\"unit\":\"KG\","
                + "\"productionLocation\":{\"description\":\"Satipo\"},\"producerName\":\"Cooperativa\",\"productionDate\":\""
                + today.minusDays(20) + "\"}").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String bareBody = pub(token(bare));
        assertThat((String) JsonPath.read(bareBody, "$.conditionEstimate.level")).isEqualTo("EXTENDED");
        assertThat((String) JsonPath.read(bareBody, "$.conditionEstimate.confidence")).isEqualTo("LOW");
        assertThat((String) JsonPath.read(bareBody, "$.conditionEstimate.referenceType")).isEqualTo("PRODUCTION");
        assertThat((Object) JsonPath.read(bareBody, "$.harvestDate")).isNull();
        assertThat((Object) JsonPath.read(bareBody, "$.marketAge")).isNull();
        assertThat((List<?>) JsonPath.read(bareBody, "$.route.legs")).isEmpty();
        assertThat((List<?>) JsonPath.read(bareBody, "$.environment")).isEmpty();

        // --- Token revocado: deja de resolver aunque la ficha este en cache ---
        pub(token);
        PublicLotToken t = tokens.findFirstByLot_IdAndStatusOrderByCreatedAtDesc(UUID.fromString(lot), PublicTokenStatus.ACTIVE)
                .orElseThrow();
        t.revoke(Instant.now());
        tokens.save(t);
        mvc.perform(get("/api/v1/public/traceability/" + token)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PUBLIC_TRACEABILITY_NOT_FOUND"));
    }
}
