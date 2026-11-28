package site.clikplus.App_AgroRuta.lots;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/**
 * Escenario de aceptacion del Sprint 2 (H2 en modo PostgreSQL + migraciones Flyway V1 y V2):
 * lote de 1000 kg -> ficha publica -> evento -> movimiento -> division 400/350/250 -> genealogia ->
 * historial -> ficha publica de sublotes -> divisiones invalidas rechazadas.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LotHistoryAndGenealogyFlowTest {

    private static final String LOT_1000_KG = """
            {
              "productType": "AVOCADO", "variety": "HASS", "quantity": 1000, "unit": "KG",
              "productionLocation": { "description": "Huaral, Lima, Peru", "latitude": -11.495, "longitude": -77.207 },
              "producerName": "Asociacion de Productores de Huaral", "harvestDate": "2026-11-02"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void sprint2AcceptanceScenario() throws Exception {
        // 1. Lote original de 1000 kg
        String lot = postJson("/api/v1/lots", LOT_1000_KG).andExpect(status().isCreated())
                .andExpect(jsonPath("$.availableQuantity").value(1000))
                .andReturn().getResponse().getContentAsString();
        String lotId = JsonPath.read(lot, "$.id");
        String lotCode = JsonPath.read(lot, "$.code");
        assertThat(JsonPath.<String>read(lot, "$.rootLotId")).isEqualTo(lotId);
        String token = tokenOf(JsonPath.read(lot, "$.publicTraceabilityUrl"));

        // 2. Ficha publica via QR: ya incluye el evento automatico de alta
        mockMvc.perform(get("/api/v1/public/traceability/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[0].type").value("LOT_REGISTERED"))
                .andExpect(jsonPath("$.genealogy.isSubLot").value(false))
                .andExpect(jsonPath("$.genealogy.originalLotCode").value(lotCode));

        // 3. Evento de trazabilidad (ocurrido antes del alta: cosecha)
        postJson("/api/v1/lots/" + lotId + "/events", """
                { "eventType": "HARVESTED", "occurredAt": "2026-11-02T08:00:00-05:00",
                  "description": "Cosecha manual en campo", "actorName": "Juan Perez (privado)",
                  "location": { "description": "Fundo Las Palmas, Huaral", "latitude": -11.49, "longitude": -77.2 },
                  "quantity": 1000, "unit": "KG" }
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("HARVESTED"))
                .andExpect(jsonPath("$.source").value("USER"))
                .andExpect(jsonPath("$.occurredAt").value("2026-11-02T13:00:00Z"))
                .andExpect(jsonPath("$.recordedAt").isNotEmpty());

        // Evento privado: no debe aparecer en la ficha publica
        postJson("/api/v1/lots/" + lotId + "/events", """
                { "eventType": "RECEIVED", "occurredAt": "2026-11-03T09:00:00Z",
                  "description": "Recepcion interna (nota privada)", "publicVisible": false }
                """).andExpect(status().isCreated());

        // 4. Movimiento del lote
        postJson("/api/v1/lots/" + lotId + "/movements", """
                { "origin": { "description": "Fundo Las Palmas, Huaral", "latitude": -11.49, "longitude": -77.2 },
                  "destination": { "description": "Centro de acopio Huacho" },
                  "occurredAt": "2026-11-04T10:00:00Z", "actorName": "Transportes X (privado)" }
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("MOVED"))
                .andExpect(jsonPath("$.fromLocation.description").value("Fundo Las Palmas, Huaral"))
                .andExpect(jsonPath("$.toLocation.description").value("Centro de acopio Huacho"))
                .andExpect(jsonPath("$.description").value("Traslado de Fundo Las Palmas, Huaral a Centro de acopio Huacho"));
        mockMvc.perform(get("/api/v1/lots/" + lotId + "/movements"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));

        // 5. Division en 400 / 350 / 250 kg
        String division = postJson("/api/v1/lots/" + lotId + "/subdivisions", """
                { "parts": [ {"quantity": 400, "unit": "KG"}, {"quantity": 350, "unit": "KG"},
                             {"quantity": 250, "unit": "KG"} ], "actorName": "Operador acopio" }
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.parentLot.availableQuantity").value(0))
                .andExpect(jsonPath("$.parentLot.quantity").value(1000))
                .andExpect(jsonPath("$.subLots", hasSize(3)))
                .andExpect(jsonPath("$.subLots[*].quantity", contains(400, 350, 250)))
                .andExpect(jsonPath("$.subLots[*].parentLotId", contains(lotId, lotId, lotId)))
                .andExpect(jsonPath("$.subLots[*].rootLotId", contains(lotId, lotId, lotId)))
                .andExpect(jsonPath("$.subLots[0].harvestDate").value("2026-11-02"))
                .andExpect(jsonPath("$.subLots[0].producerName").value("Asociacion de Productores de Huaral"))
                .andReturn().getResponse().getContentAsString();
        List<String> subIds = JsonPath.read(division, "$.subLots[*].id");
        List<String> subUrls = JsonPath.read(division, "$.subLots[*].publicTraceabilityUrl");
        assertThat(subIds).doesNotHaveDuplicates().doesNotContain(lotId);
        assertThat(subUrls.stream().map(LotHistoryAndGenealogyFlowTest::tokenOf)).doesNotHaveDuplicates()
                .doesNotContain(token);

        // 6. Genealogia de los tres sublotes
        for (String subId : subIds) {
            mockMvc.perform(get("/api/v1/lots/" + subId + "/genealogy"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lot.id").value(subId))
                    .andExpect(jsonPath("$.lot.depth").value(1))
                    .andExpect(jsonPath("$.originalLot.id").value(lotId))
                    .andExpect(jsonPath("$.parentLot.id").value(lotId))
                    .andExpect(jsonPath("$.ancestors[*].id", contains(lotId)))
                    .andExpect(jsonPath("$.children", hasSize(0)))
                    .andExpect(jsonPath("$.tree.id").value(lotId))
                    .andExpect(jsonPath("$.tree.children", hasSize(3)))
                    .andExpect(jsonPath("$.events[*].eventType", hasItem("SUBDIVIDED")))
                    .andExpect(jsonPath("$.events[*].eventType", hasItem("CREATED_FROM_SUBDIVISION")));
        }
        mockMvc.perform(get("/api/v1/lots/" + lotId + "/genealogy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentLot").doesNotExist())
                .andExpect(jsonPath("$.children[*].id", contains(subIds.toArray())));

        // 7. Historial cronologico del lote original
        mockMvc.perform(get("/api/v1/lots/" + lotId + "/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].eventType",
                        contains("HARVESTED", "RECEIVED", "MOVED", "LOT_REGISTERED", "SUBDIVIDED")));
        // Historial de un sublote con ancestros: hereda la historia del padre hasta la division
        mockMvc.perform(get("/api/v1/lots/" + subIds.get(0) + "/events?includeAncestors=true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].eventType", contains("HARVESTED", "RECEIVED", "MOVED",
                        "LOT_REGISTERED", "SUBDIVIDED", "CREATED_FROM_SUBDIVISION")));

        // 8. Ficha publica de los sublotes sin informacion privada
        for (String subUrl : subUrls) {
            String subToken = tokenOf(subUrl);
            String pub = mockMvc.perform(get("/api/v1/public/traceability/" + subToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.genealogy.isSubLot").value(true))
                    .andExpect(jsonPath("$.genealogy.originalLotCode").value(lotCode))
                    .andExpect(jsonPath("$.genealogy.parentLotCode").value(lotCode))
                    .andExpect(jsonPath("$.genealogy.lineage", contains(lotCode)))
                    .andExpect(jsonPath("$.harvestDate").value("2026-11-02"))
                    .andExpect(jsonPath("$.events[*].type", hasItem("HARVESTED")))
                    .andExpect(jsonPath("$.events[*].type", hasItem("MOVED")))
                    .andExpect(jsonPath("$.events[*].type", not(hasItem("RECEIVED"))))
                    .andExpect(jsonPath("$.events[*].type", hasItem("CREATED_FROM_SUBDIVISION")))
                    .andReturn().getResponse().getContentAsString();
            assertThat(pub).doesNotContain(lotId).doesNotContain(subToken).doesNotContain(token)
                    .doesNotContain("privado").doesNotContain("Operador acopio")
                    .doesNotContain("-11.49").doesNotContain("-77.2")
                    .doesNotContain("availableQuantity").doesNotContain("actorName");
            for (String id : subIds) {
                assertThat(pub).doesNotContain(id);
            }
        }

        // 9. Division invalida: el lote original ya no tiene disponible (evita dividir dos veces)
        postJson("/api/v1/lots/" + lotId + "/subdivisions", """
                { "parts": [ {"quantity": 1, "unit": "KG"}, {"quantity": 1, "unit": "KG"} ] }
                """).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABLE_QUANTITY"));

        // Divisiones sucesivas: el sublote de 400 kg se divide en 300 + 100 (nivel 2)
        String second = postJson("/api/v1/lots/" + subIds.get(0) + "/subdivisions", """
                { "parts": [ {"quantity": 300, "unit": "KG"}, {"quantity": 100, "unit": "KG"} ] }
                """).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String grandChildId = JsonPath.read(second, "$.subLots[0].id");
        mockMvc.perform(get("/api/v1/lots/" + grandChildId + "/genealogy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lot.depth").value(2))
                .andExpect(jsonPath("$.originalLot.id").value(lotId))
                .andExpect(jsonPath("$.parentLot.id").value(subIds.get(0)))
                .andExpect(jsonPath("$.ancestors[*].id", contains(lotId, subIds.get(0))));
        String grandChildToken = tokenOf(JsonPath.read(second, "$.subLots[0].publicTraceabilityUrl"));
        mockMvc.perform(get("/api/v1/public/traceability/" + grandChildToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.genealogy.lineage", contains(lotCode, JsonPath.<String>read(division,
                        "$.subLots[0].code"))))
                .andExpect(jsonPath("$.events[*].type", hasItem("HARVESTED")));
    }

    @Test
    void invalidSubdivisionsAreRejected() throws Exception {
        String lot = postJson("/api/v1/lots", LOT_1000_KG).andReturn().getResponse().getContentAsString();
        String lotId = JsonPath.read(lot, "$.id");
        String url = "/api/v1/lots/" + lotId + "/subdivisions";

        // Suma mayor al disponible
        postJson(url, """
                { "parts": [ {"quantity": 600, "unit": "KG"}, {"quantity": 500, "unit": "KG"} ] }
                """).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_AVAILABLE_QUANTITY"));
        // Cantidad negativa o cero
        postJson(url, """
                { "parts": [ {"quantity": -100, "unit": "KG"}, {"quantity": 0, "unit": "KG"} ] }
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        // Una sola parte
        postJson(url, """
                { "parts": [ {"quantity": 100, "unit": "KG"} ] }
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("parts"));
        // Unidad distinta a la del padre
        postJson(url, """
                { "parts": [ {"quantity": 100, "unit": "BOX"}, {"quantity": 100, "unit": "KG"} ] }
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("parts[0].unit"));
        // Lote inexistente
        postJson("/api/v1/lots/00000000-0000-0000-0000-000000000000/subdivisions", """
                { "parts": [ {"quantity": 1, "unit": "KG"}, {"quantity": 1, "unit": "KG"} ] }
                """).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LOT_NOT_FOUND"));

        // Ninguna division invalida consumio cantidad
        mockMvc.perform(get("/api/v1/lots/" + lotId))
                .andExpect(jsonPath("$.availableQuantity").value(1000));

        // Division parcial valida: el remanente queda disponible en el padre
        postJson(url, """
                { "parts": [ {"quantity": 200, "unit": "KG"}, {"quantity": 300, "unit": "KG"} ] }
                """).andExpect(status().isCreated())
                .andExpect(jsonPath("$.parentLot.availableQuantity").value(500));
    }

    @Test
    void invalidEventsAreRejected() throws Exception {
        String lot = postJson("/api/v1/lots", LOT_1000_KG).andReturn().getResponse().getContentAsString();
        String url = "/api/v1/lots/" + JsonPath.<String>read(lot, "$.id") + "/events";

        // Tipo reservado al sistema
        postJson(url, """
                { "eventType": "SUBDIVIDED", "occurredAt": "2026-11-03T09:00:00Z", "description": "x" }
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("eventType"));
        // Fecha futura
        postJson(url, """
                { "eventType": "RECEIVED", "occurredAt": "2099-01-01T00:00:00Z", "description": "x" }
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("occurredAt"));
        // Correccion sin evento corregido
        postJson(url, """
                { "eventType": "CORRECTION_RECORDED", "occurredAt": "2026-11-03T09:00:00Z", "description": "x" }
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("correctsEventId"));
        // Tipo desconocido
        postJson(url, """
                { "eventType": "TELEPORTED", "occurredAt": "2026-11-03T09:00:00Z", "description": "x" }
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        // Correccion valida que referencia un evento existente
        String original = postJson(url, """
                { "eventType": "RECEIVED", "occurredAt": "2026-11-03T09:00:00Z", "description": "Recepcion 900 kg" }
                """).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        postJson(url, """
                { "eventType": "CORRECTION_RECORDED", "occurredAt": "2026-11-03T09:30:00Z",
                  "description": "Correccion: la recepcion fue de 1000 kg", "correctsEventId": "%s" }
                """.formatted(JsonPath.<String>read(original, "$.id")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.relatedEventId").value(JsonPath.<String>read(original, "$.id")));
    }

    private ResultActions postJson(String url, String body) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String tokenOf(String publicUrl) {
        return publicUrl.substring(publicUrl.lastIndexOf('/') + 1);
    }
}
