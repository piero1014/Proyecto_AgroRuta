package site.clikplus.App_AgroRuta.lots;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/**
 * Prueba de integracion minima del incremento del Sprint 1 (H2 en modo PostgreSQL + migraciones Flyway):
 * alta de lote -> URL publica con token opaco -> consulta publica sin datos internos.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LotTraceabilityFlowTest {

    private static final String VALID_LOT = """
            {
              "productType": "AVOCADO",
              "variety": "HASS",
              "quantity": 1000,
              "unit": "KG",
              "productionLocation": {
                "description": "Huaral, Lima, Peru",
                "latitude": -11.495,
                "longitude": -77.207
              },
              "producerName": "Asociacion de Productores de Huaral",
              "harvestDate": "2026-11-02"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createLotThenQueryPublicTraceability() throws Exception {
        String body = mockMvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON).content(VALID_LOT))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.code").value(matchesPattern("^LOT-\\d{4}-\\d{6}$")))
                .andExpect(jsonPath("$.quantity").value(1000))
                .andExpect(jsonPath("$.unit").value("KG"))
                .andExpect(jsonPath("$.traceabilityStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.publicTraceabilityUrl")
                        .value(matchesPattern("^http://localhost:8080/lote/[A-Za-z0-9_-]{43}$")))
                .andReturn().getResponse().getContentAsString();

        String id = JsonPath.read(body, "$.id");
        String publicUrl = JsonPath.read(body, "$.publicTraceabilityUrl");
        String token = publicUrl.substring(publicUrl.lastIndexOf('/') + 1);
        assertThat(token).doesNotContain(id).doesNotContain(id.replace("-", ""));

        // Consulta operativa por id
        mockMvc.perform(get("/api/v1/lots/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicTraceabilityUrl").value(publicUrl));

        // Listado: el lote aparece, sin la URL publica
        mockMvc.perform(get("/api/v1/lots?page=0&size=50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id").value(hasItem(id)))
                .andExpect(jsonPath("$.content[0].publicTraceabilityUrl").doesNotExist());

        // Consulta publica: solo campos publicos
        String publicBody = mockMvc.perform(get("/api/v1/public/traceability/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lotCode").value(JsonPath.<String>read(body, "$.code")))
                .andExpect(jsonPath("$.product.type").value("AVOCADO"))
                .andExpect(jsonPath("$.product.variety").value("HASS"))
                .andExpect(jsonPath("$.origin.publicProducerName").value("Asociacion de Productores de Huaral"))
                .andExpect(jsonPath("$.origin.locationDescription").value("Huaral, Lima, Peru"))
                .andExpect(jsonPath("$.harvestDate").value("2026-11-02"))
                .andExpect(jsonPath("$.quantity.value").value(1000))
                .andExpect(jsonPath("$.quantity.unit").value("KG"))
                .andExpect(jsonPath("$.events").isArray())
                .andExpect(jsonPath("$.lastUpdatedAt").isNotEmpty())
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.publicToken").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        assertThat(publicBody).doesNotContain(id).doesNotContain(token)
                .doesNotContain("-11.495").doesNotContain("-77.207");

        // URL del QR abierta en navegador -> redireccion a la consulta publica
        mockMvc.perform(get("/lote/" + token))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/api/v1/public/traceability/" + token));
    }

    @Test
    void unknownPublicTokenReturns404WithContractError() throws Exception {
        mockMvc.perform(get("/api/v1/public/traceability/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("PUBLIC_TRACEABILITY_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/v1/public/traceability/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"));
    }

    @Test
    void invalidLotIsRejectedWithValidationError() throws Exception {
        String invalid = """
                { "productType": "AVOCADO", "quantity": -5, "unit": "KG",
                  "productionLocation": { "description": "Huaral" },
                  "producerName": "X", "harvestDate": "2026-11-02" }
                """;
        mockMvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("quantity"));
    }

    @Test
    void lotWithoutAnyDateIsRejected() throws Exception {
        String noDates = """
                { "productType": "AVOCADO", "quantity": 10, "unit": "BOX",
                  "productionLocation": { "description": "Huaral" }, "producerName": "X" }
                """;
        mockMvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON).content(noDates))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("harvestDate"));
    }

    @Test
    void unknownUnitIsRejectedAsMalformed() throws Exception {
        String badUnit = VALID_LOT.replace("\"KG\"", "\"LIBRAS\"");
        mockMvc.perform(post("/api/v1/lots").contentType(MediaType.APPLICATION_JSON).content(badUnit))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }
}
