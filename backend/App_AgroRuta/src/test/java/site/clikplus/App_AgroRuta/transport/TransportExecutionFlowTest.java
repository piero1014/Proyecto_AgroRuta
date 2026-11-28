package site.clikplus.App_AgroRuta.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import site.clikplus.App_AgroRuta.support.MutableClock;

/**
 * Escenario de demostracion del Sprint 4 (H2 modo PostgreSQL + migraciones V1..V4), con reloj controlado:
 * acuerdo logistico -> operacion -> vehiculo -> preparacion -> inicio -> GPS (offline, desordenado, reenviado)
 * -> observaciones ambientales -> llegada -> entrega parcial -> finalizacion -> eventos y genealogia.
 */
@SpringBootTest
@AutoConfigureMockMvc
class TransportExecutionFlowTest {

    @TestConfiguration
    static class ClockOverride {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock clock;

    @Test
    void sprint4DemoScenario() throws Exception {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of("America/Lima")));
        String producer = participant("Productores Huaral S4", "PRODUCER", "[]");
        String intermediary = participant("Acopio Lima S4", "INTERMEDIARY", "[]");
        String carrier = participant("Transportes Andinos S4", "CARRIER", "[]");

        // Genealogia: lote A (1000) -> sublotes S1 (600) y S2 (400); lote B (300) original
        String lotA = lot(1000);
        String div = postJson("/api/v1/lots/" + lotA + "/subdivisions", """
                { "parts": [ {"quantity": 600, "unit": "KG"}, {"quantity": 400, "unit": "KG"} ] }""")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String s1 = JsonPath.read(div, "$.subLots[0].id");
        String lotACode = JsonPath.read(div, "$.parentLot.code");
        String lotB = lot(300);

        // Acuerdo comercial (S1 600 + B 300) y acuerdo logistico vinculado
        String offerId = id(postJson("/api/v1/offers", """
                { "sellerParticipantId": "%s", "actingCapability": "PRODUCER", "productType": "AVOCADO",
                  "quantity": 900, "unit": "KG", "priceMode": "NEGOTIABLE", "unitPrice": 5, "currency": "PEN",
                  "items": [ {"lotId": "%s", "quantity": 600, "unit": "KG"}, {"lotId": "%s", "quantity": 300, "unit": "KG"} ],
                  "pickupLocation": { "description": "Huaral, Lima" }, "availableFrom": "%s" }"""
                .formatted(producer, s1, lotB, today)));
        String neg = id(postJson("/api/v1/product-listings/" + offerId + "/negotiations", """
                { "participantId": "%s", "actingCapability": "BUYER", "quantity": 900, "unit": "KG",
                  "unitPrice": 5, "currency": "PEN" }""".formatted(intermediary)));
        String commercialId = JsonPath.read(postJson("/api/v1/negotiations/" + neg + "/accept", party(producer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.commercialAgreement.id");
        String request = id(postJson("/api/v1/transport-requests", """
                { "requesterParticipantId": "%s", "actingCapability": "BUYER", "cargoDescription": "Palta 900 kg",
                  "quantity": 900, "unit": "KG", "pickupLocation": { "description": "Huaral, Lima" },
                  "deliveryLocation": { "description": "Mercado Mayorista de Lima" }, "requiredDate": "%s",
                  "refrigerationRequired": true, "relatedCommercialAgreementId": "%s" }"""
                .formatted(intermediary, today.plusDays(1), commercialId)));
        String tneg = id(postJson("/api/v1/transport-listings/" + request + "/negotiations", """
                { "participantId": "%s", "actingCapability": "CARRIER", "quantity": 900, "unit": "KG",
                  "unitPrice": 800, "pricingBasis": "FLAT", "currency": "PEN" }""".formatted(carrier)));
        String logisticsId = JsonPath.read(postJson("/api/v1/negotiations/" + tneg + "/accept", party(intermediary))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.logisticsAgreement.id");

        // 1. Consultar el acuerdo logistico aceptado
        mockMvc.perform(get("/api/v1/logistics-agreements/" + logisticsId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.relatedCommercialAgreementId").value(commercialId));

        // Crear la operacion: precarga los lotes del acuerdo comercial
        postJson("/api/v1/logistics-agreements/" + logisticsId + "/transport-operations",
                "{ \"participantId\": \"" + intermediary + "\" }")
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_TRANSPORT_CARRIER"));
        String op = postJson("/api/v1/logistics-agreements/" + logisticsId + "/transport-operations", """
                { "participantId": "%s", "trackingIntervalMinutes": 15 }""".formatted(carrier))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.trackingIntervalMinutes").value(15))
                .andExpect(jsonPath("$.origin").value("Huaral, Lima"))
                .andExpect(jsonPath("$.destination").value("Mercado Mayorista de Lima"))
                .andExpect(jsonPath("$.lots[*].lotId", contains(s1, lotB)))
                .andExpect(jsonPath("$.allowedActions", contains("ASSIGN", "CANCEL")))
                .andReturn().getResponse().getContentAsString();
        String opId = JsonPath.read(op, "$.id");
        String base = "/api/v1/transport-operations/" + opId;
        postJson("/api/v1/logistics-agreements/" + logisticsId + "/transport-operations", party(carrier))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRANSPORT_OPERATION_ALREADY_EXISTS"));

        // 2. Asignar vehiculo y preparar
        postJson(base + "/start", party(carrier))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSPORT_TRANSITION"));
        postJson(base + "/tracking-points", """
                { "points": [ { "latitude": -11.5, "longitude": -77.2, "capturedAt": "%s", "gpsAccuracyMeters": 8,
                  "source": "DEVICE_GPS" } ] }""".formatted(clock.instant()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRACKING_NOT_ACTIVE"));
        postJson(base + "/assign", """
                { "participantId": "%s", "vehicle": { "plate": "ABC-123", "vehicleType": "REFRIGERATED_TRUCK",
                  "description": "Furgon refrigerado 5 t" }, "driverName": "Conductor Privado" }""".formatted(carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.vehicle.plate").value("ABC-123"));
        clock.advance(Duration.ofMinutes(10));
        postJson(base + "/prepare", party(carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("READY"));

        // 3. Iniciar
        clock.advance(Duration.ofMinutes(5));
        Instant t0 = clock.instant();
        postJson(base + "/start", party(carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_TRANSIT"))
                .andExpect(jsonPath("$.startedAt").value(t0.toString()));
        // No se cancela el acuerdo logistico con el transporte iniciado
        postJson("/api/v1/logistics-agreements/" + logisticsId + "/cancel", party(intermediary))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRANSPORT_ALREADY_STARTED"));

        // 4. Ubicaciones GPS enviadas en lote tras recuperar conectividad (desordenadas, con duplicado e invalidas)
        clock.advance(Duration.ofMinutes(60));
        String batch = """
                { "points": [
                  { "clientPointId": "00000000-0000-0000-0000-000000000001", "latitude": -11.40, "longitude": -77.15,
                    "capturedAt": "%s", "gpsAccuracyMeters": 12, "speed": 16.5, "source": "DEVICE_GPS", "deviceReference": "android-01" },
                  { "clientPointId": "00000000-0000-0000-0000-000000000002", "latitude": -11.48, "longitude": -77.19,
                    "capturedAt": "%s", "gpsAccuracyMeters": 8, "source": "DEVICE_GPS", "deviceReference": "android-01" },
                  { "clientPointId": "00000000-0000-0000-0000-000000000003", "latitude": -11.95, "longitude": -77.06,
                    "capturedAt": "%s", "gpsAccuracyMeters": 30, "source": "DEVICE_NETWORK", "deviceReference": "android-01" },
                  { "clientPointId": "00000000-0000-0000-0000-000000000002", "latitude": -11.48, "longitude": -77.19,
                    "capturedAt": "%s", "gpsAccuracyMeters": 8, "source": "DEVICE_GPS" },
                  { "clientPointId": "00000000-0000-0000-0000-000000000004", "latitude": 95, "longitude": -77.1,
                    "capturedAt": "%s", "gpsAccuracyMeters": 8, "source": "DEVICE_GPS" },
                  { "clientPointId": "00000000-0000-0000-0000-000000000005", "latitude": -11.5, "longitude": -77.2,
                    "capturedAt": "%s", "gpsAccuracyMeters": 8, "source": "DEVICE_GPS" } ] }
                """.formatted(t0.plus(Duration.ofMinutes(20)), t0.plus(Duration.ofMinutes(5)),
                t0.plus(Duration.ofMinutes(50)), t0.plus(Duration.ofMinutes(5)), t0.plus(Duration.ofMinutes(30)),
                t0.minus(Duration.ofMinutes(10)));
        postJson(base + "/tracking-points", batch)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(6))
                .andExpect(jsonPath("$.accepted").value(3))
                .andExpect(jsonPath("$.duplicates").value(1))
                .andExpect(jsonPath("$.rejected[*].field", contains("latitude", "capturedAt")));
        // Reenvio completo del mismo lote: idempotente
        postJson(base + "/tracking-points", batch)
                .andExpect(jsonPath("$.accepted").value(0)).andExpect(jsonPath("$.duplicates").value(4));

        // 5. Historial, ultima posicion (por captura, no por llegada) e intervalo
        mockMvc.perform(get(base + "/tracking-points/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capturedAt").value(t0.plus(Duration.ofMinutes(50)).toString()))
                .andExpect(jsonPath("$.receivedAt").value(clock.instant().toString()))
                .andExpect(jsonPath("$.source").value("DEVICE_NETWORK"));
        mockMvc.perform(get(base + "/tracking-points"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[*].clientPointId", contains("00000000-0000-0000-0000-000000000002",
                        "00000000-0000-0000-0000-000000000001", "00000000-0000-0000-0000-000000000003")));
        mockMvc.perform(get(base + "/tracking-points").param("from", t0.plus(Duration.ofMinutes(10)).toString())
                .param("to", t0.plus(Duration.ofMinutes(30)).toString()))
                .andExpect(jsonPath("$.content[*].clientPointId", contains("00000000-0000-0000-0000-000000000001")));

        // 6. Observaciones ambientales: sensor fisico vs estimacion meteorologica; reglas de fuente/ambito
        postJson(base + "/environmental-observations", """
                { "observations": [
                  { "clientObservationId": "10000000-0000-0000-0000-000000000001", "variable": "AIR_TEMPERATURE",
                    "value": 6.5, "unit": "CELSIUS", "scope": "CARGO_COMPARTMENT", "sourceType": "PHYSICAL_SENSOR",
                    "sensorReference": "LOGGER-01", "capturedAt": "%s" },
                  { "variable": "RELATIVE_HUMIDITY", "value": 88, "unit": "PERCENT", "scope": "CARGO_COMPARTMENT",
                    "sourceType": "PHYSICAL_SENSOR", "sensorReference": "LOGGER-01", "capturedAt": "%s" },
                  { "variable": "AIR_TEMPERATURE", "value": 24, "unit": "CELSIUS", "scope": "OUTDOOR_AMBIENT",
                    "sourceType": "WEATHER_ESTIMATE", "provider": "Servicio meteorologico (estimado)",
                    "capturedAt": "%s", "latitude": -11.4, "longitude": -77.15 },
                  { "variable": "AIR_TEMPERATURE", "value": 20, "unit": "CELSIUS", "scope": "CARGO_COMPARTMENT",
                    "sourceType": "WEATHER_ESTIMATE", "provider": "X", "capturedAt": "%s" },
                  { "variable": "AIR_TEMPERATURE", "value": 20, "unit": "PERCENT", "scope": "OUTDOOR_AMBIENT",
                    "sourceType": "MANUAL_READING", "capturedAt": "%s" },
                  { "variable": "AIR_TEMPERATURE", "value": 7, "unit": "CELSIUS", "scope": "CARGO_COMPARTMENT",
                    "sourceType": "PHYSICAL_SENSOR", "capturedAt": "%s" } ] }
                """.formatted(t0.plus(Duration.ofMinutes(20)), t0.plus(Duration.ofMinutes(20)),
                t0.plus(Duration.ofMinutes(20)), t0.plus(Duration.ofMinutes(20)), t0.plus(Duration.ofMinutes(20)),
                t0.plus(Duration.ofMinutes(20))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(3))
                .andExpect(jsonPath("$.rejected[*].field", contains("scope", "unit", "sensorReference")));
        mockMvc.perform(get(base + "/environmental-observations?sourceType=WEATHER_ESTIMATE"))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].measured").value(false))
                .andExpect(jsonPath("$.content[0].interpretation", containsString("estimacion meteorologica")))
                .andExpect(jsonPath("$.content[0].interpretation", containsString("No representa la temperatura interna del producto")));
        mockMvc.perform(get(base + "/environmental-observations?scope=CARGO_COMPARTMENT&variable=AIR_TEMPERATURE"))
                .andExpect(jsonPath("$.content[0].value").value(6.5))
                .andExpect(jsonPath("$.content[0].measured").value(true));

        // 7. Llegada al destino; un punto capturado despues de la llegada se rechaza
        clock.advance(Duration.ofMinutes(60));
        postJson(base + "/arrive", party(carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ARRIVED"));
        clock.advance(Duration.ofMinutes(5));
        postJson(base + "/tracking-points", """
                { "points": [ { "latitude": -12.0, "longitude": -77.0, "capturedAt": "%s", "gpsAccuracyMeters": 5,
                  "source": "DEVICE_GPS" } ] }""".formatted(clock.instant()))
                .andExpect(jsonPath("$.accepted").value(0)).andExpect(jsonPath("$.rejected[0].field").value("capturedAt"));

        // 8. Confirmar cantidades entregadas (validaciones y entrega parcial)
        postJson(base + "/delivery", delivery(carrier, "CARRIER", "PARTIAL", s1, 580, lotB, 300))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_AUTHORIZED_RECEIVER"));
        postJson(base + "/delivery", delivery(intermediary, "BUYER", "PARTIAL", s1, 650, lotB, 300))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("lots[0].deliveredQuantity"));
        postJson(base + "/delivery", delivery(intermediary, "BUYER", "ACCEPTED", s1, 580, lotB, 300))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("receptionStatus"));
        postJson(base + "/delivery", delivery(intermediary, "BUYER", "PARTIAL", s1, 580, lotB, 300))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.receptionStatus").value("PARTIAL"))
                .andExpect(jsonPath("$.receiver.capability").value("BUYER"))
                .andExpect(jsonPath("$.lots[*].deliveredQuantity", contains(580, 300)))
                .andExpect(jsonPath("$.lots[*].rejectedQuantity", contains(20, 0)));
        postJson(base + "/delivery", delivery(intermediary, "BUYER", "PARTIAL", s1, 580, lotB, 300))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSPORT_TRANSITION"));

        // 9. Finalizar
        clock.advance(Duration.ofMinutes(10));
        postJson(base + "/complete", party(carrier))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.allowedActions", hasSize(0)));

        // 10. Eventos de trazabilidad generados (solo hitos; los puntos GPS no son eventos)
        String s1Events = mockMvc.perform(get("/api/v1/lots/" + s1 + "/events"))
                .andExpect(jsonPath("$[*].eventType", hasItems("SALE_AGREED", "DISPATCHED", "MOVED", "DELIVERED",
                        "DELIVERY_REJECTED")))
                .andExpect(jsonPath("$[?(@.eventType=='DISPATCHED')].relatedOperationId", contains(opId)))
                .andExpect(jsonPath("$[?(@.eventType=='DELIVERED')].quantity", contains(580)))
                .andExpect(jsonPath("$[?(@.eventType=='MOVED')].toLocation.description", contains("Mercado Mayorista de Lima")))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Object>>read(s1Events, "$[?(@.relatedOperationId=='" + opId + "')]")).hasSize(4);
        mockMvc.perform(get("/api/v1/lots/" + lotB + "/events"))
                .andExpect(jsonPath("$[*].eventType", not(hasItem("DELIVERY_REJECTED"))))
                .andExpect(jsonPath("$[?(@.eventType=='DELIVERED')].quantity", contains(300)));
        String s1Url = JsonPath.read(mockMvc.perform(get("/api/v1/lots/" + s1)).andReturn().getResponse()
                .getContentAsString(), "$.publicTraceabilityUrl");
        String pub = mockMvc.perform(get("/api/v1/public/traceability/" + s1Url.substring(s1Url.lastIndexOf('/') + 1)))
                .andExpect(jsonPath("$.events[*].type", hasItems("DISPATCHED", "MOVED", "DELIVERED")))
                .andExpect(jsonPath("$.events[*].type", not(hasItem("DELIVERY_REJECTED"))))
                .andReturn().getResponse().getContentAsString();
        // ADR-050: el recorrido publico solo lleva coordenadas reducidas a 2 decimales (sin precision, fuente ni ids)
        assertThat(pub).doesNotContain("ABC-123").doesNotContain("Conductor Privado").doesNotContain("clientPointId")
                .doesNotContain("gpsAccuracyMeters").doesNotContain("LOGGER-01").doesNotContain(opId);

        // 11. Relacion con lotes originales y sublotes
        mockMvc.perform(get(base))
                .andExpect(jsonPath("$.lots[0].lotId").value(s1))
                .andExpect(jsonPath("$.lots[0].subLot").value(true))
                .andExpect(jsonPath("$.lots[0].parentLotId").value(lotA))
                .andExpect(jsonPath("$.lots[0].rootLotId").value(lotA))
                .andExpect(jsonPath("$.lots[0].rootLotCode").value(lotACode))
                .andExpect(jsonPath("$.lots[1].lotId").value(lotB))
                .andExpect(jsonPath("$.lots[1].subLot").value(false))
                .andExpect(jsonPath("$.lots[1].rootLotId").value(lotB));
        mockMvc.perform(get("/api/v1/transport-operations?rootLotId=" + lotA))
                .andExpect(jsonPath("$.content[*].id", contains(opId)));

        // Sin efectos comerciales: el acuerdo y las cantidades comprometidas no cambian; no hay transferencia
        mockMvc.perform(get("/api/v1/commercial-agreements/" + commercialId))
                .andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.quantity").value(900));
        mockMvc.perform(get("/api/v1/lots/" + s1))
                .andExpect(jsonPath("$.committedQuantity").value(600)).andExpect(jsonPath("$.availableQuantity").value(0));
        mockMvc.perform(get("/api/v1/lots/" + s1 + "/events"))
                .andExpect(jsonPath("$[*].eventType", not(hasItem("TRANSFERRED"))));
    }

    @Test
    void independentTransportCargoRulesAndCancellation() throws Exception {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of("America/Lima")));
        String producer = participant("Productor Independiente", "PRODUCER", "[]");
        String carrier = participant("Carrier Independiente", "CARRIER", "[]");
        String lot = lot(1000);
        String transportOffer = id(postJson("/api/v1/transport-offers", """
                { "carrierParticipantId": "%s", "vehicleType": "TRUCK", "capacityQuantity": 5000, "capacityUnit": "KG",
                  "operatingZone": { "description": "Lima Norte" }, "availableFrom": "%s", "refrigerated": false,
                  "priceMode": "NEGOTIABLE", "rate": 500, "pricingBasis": "FLAT", "currency": "PEN" }"""
                .formatted(carrier, today)));
        String op1 = operationFor(transportOffer, producer, carrier, 500, today);
        String op2 = operationFor(transportOffer, producer, carrier, 600, today);
        for (String op : List.of(op1, op2)) {
            postJson("/api/v1/transport-operations/" + op + "/assign", """
                    { "participantId": "%s", "vehicle": { "plate": "XYZ-987", "vehicleType": "TRUCK" } }"""
                    .formatted(carrier)).andExpect(status().isOk());
        }
        String base1 = "/api/v1/transport-operations/" + op1;
        // Sin acuerdo comercial no hay precarga: la carga es obligatoria
        postJson(base1 + "/prepare", party(carrier))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("lots"));
        postJson(base1 + "/prepare", cargo(carrier, lot, 700))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("lots"));
        postJson(base1 + "/prepare", cargo(carrier, lot, 500))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("READY"));
        // La misma cantidad fisica no puede asignarse a dos transportes en curso
        postJson("/api/v1/transport-operations/" + op2 + "/prepare", cargo(carrier, lot, 600))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABLE_QUANTITY"));
        // Cancelar (contratante) antes de iniciar libera la carga; no genera eventos
        postJson(base1 + "/cancel", "{ \"participantId\": \"" + producer + "\", \"reason\": \"Cambio de fecha\" }")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        postJson(base1 + "/start", party(carrier))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSPORT_TRANSITION"));
        postJson("/api/v1/transport-operations/" + op2 + "/prepare", cargo(carrier, lot, 600))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/lots/" + lot + "/events"))
                .andExpect(jsonPath("$[*].eventType", not(hasItem("DISPATCHED"))));
        // Cancelar el acuerdo logistico cancela la operacion no iniciada
        String agreement2 = JsonPath.read(mockMvc.perform(get("/api/v1/transport-operations/" + op2))
                .andReturn().getResponse().getContentAsString(), "$.logisticsAgreementId");
        postJson("/api/v1/logistics-agreements/" + agreement2 + "/cancel", party(producer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/transport-operations/" + op2)).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    // ------------------------------------------------------------------ helpers

    private String operationFor(String transportOffer, String shipper, String carrier, int kg, LocalDate today)
            throws Exception {
        String neg = id(postJson("/api/v1/transport-listings/" + transportOffer + "/negotiations", """
                { "participantId": "%s", "actingCapability": "PRODUCER", "quantity": %d, "unit": "KG",
                  "unitPrice": 500, "pricingBasis": "FLAT", "currency": "PEN", "cargoDescription": "Palta",
                  "pickupLocationDescription": "Huaral", "deliveryLocationDescription": "Lima", "serviceDate": "%s" }"""
                .formatted(shipper, kg, today.plusDays(1))));
        String la = JsonPath.read(postJson("/api/v1/negotiations/" + neg + "/accept", party(carrier))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.logisticsAgreement.id");
        return id(postJson("/api/v1/logistics-agreements/" + la + "/transport-operations", party(carrier))
                .andExpect(jsonPath("$.lots", hasSize(0))));
    }

    private static String cargo(String participant, String lot, int kg) {
        return """
                { "participantId": "%s", "lots": [ { "lotId": "%s", "quantity": %d, "unit": "KG" } ] }"""
                .formatted(participant, lot, kg);
    }

    private static String delivery(String receiver, String cap, String status, String lot1, int q1, String lot2, int q2) {
        return """
                { "receiverParticipantId": "%s", "actingCapability": "%s", "receptionStatus": "%s",
                  "lots": [ { "lotId": "%s", "deliveredQuantity": %d }, { "lotId": "%s", "deliveredQuantity": %d } ],
                  "observations": "20 kg con dano mecanico" }""".formatted(receiver, cap, status, lot1, q1, lot2, q2);
    }

    private String participant(String name, String type, String extra) throws Exception {
        return id(postJson("/api/v1/participants", """
                { "displayName": "%s", "participantType": "%s", "capabilities": %s }""".formatted(name, type, extra)));
    }

    private String lot(int kg) throws Exception {
        return id(postJson("/api/v1/lots", """
                { "productType": "AVOCADO", "variety": "HASS", "quantity": %d, "unit": "KG",
                  "productionLocation": { "description": "Huaral, Lima, Peru", "latitude": -11.495, "longitude": -77.207 },
                  "producerName": "Asociacion de Productores de Huaral", "harvestDate": "2026-11-02" }""".formatted(kg)));
    }

    private String id(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        assertThat(result.andReturn().getResponse().getStatus()).as(body).isBetween(200, 201);
        return JsonPath.read(body, "$.id");
    }

    private static String party(String participantId) {
        return "{ \"participantId\": \"" + participantId + "\" }";
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
