package site.clikplus.App_AgroRuta.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

/** Sprint 6 (ADR-044): auto-registro por rol, login con correo y perfil privado propio. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "agroruta.security.enabled=true",
        "agroruta.security.jwt-secret=solo-para-pruebas-automatizadas-0123456789abcdef",
        // Mismas propiedades que SecurityFlowTest: ambos comparten contexto y la BD H2 en memoria.
        "agroruta.security.bootstrap-admin-username=admin.test",
        "agroruta.security.bootstrap-admin-password=Admin-Test-2026" })
class RegistrationProfileFlowTest {

    @Autowired
    private MockMvc mvc;

    private ResultActions send(MockHttpServletRequestBuilder req, String token, String body) throws Exception {
        if (token != null) {
            req.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(req);
    }

    private static String body(ResultActions r) throws Exception {
        return r.andReturn().getResponse().getContentAsString();
    }

    private static final String PRODUCER_PROFILE = "{\"documentType\":\"DNI\",\"documentNumber\":\"45678912\","
            + "\"phone\":\"+51 987654321\",\"location\":{\"description\":\"Lurin, Lima\",\"latitude\":-12.27,\"longitude\":-76.87},"
            + "\"operationZone\":\"Valle de Lurin\",\"businessType\":\"Pequeno productor\",\"mainProducts\":[\"BANANA\",\"AVOCADO\"]}";

    private static String register(String role, String name, String email, String profile) {
        return "{\"role\":\"" + role + "\",\"displayName\":\"" + name + "\",\"email\":\"" + email
                + "\",\"password\":\"Clave-Segura-1\",\"profile\":" + profile + "}";
    }

    @Test
    void selfRegistrationLoginByEmailAndOwnProfile() throws Exception {
        // --- Registro del productor: 201 con token, cuenta OPERATOR, capacidades del tipo ---
        String reg = body(send(post("/api/v1/auth/register"), null,
                register("PRODUCER", "Fundo Lurin", "Productor.Lurin@Ejemplo.pe", PRODUCER_PROFILE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("OPERATOR"))
                .andExpect(jsonPath("$.user.username").value("productor.lurin@ejemplo.pe"))
                .andExpect(jsonPath("$.user.participantDisplayName").value("Fundo Lurin")));
        String token = JsonPath.read(reg, "$.accessToken");
        assertThat(reg).doesNotContain("Clave-Segura-1");

        // Correo repetido (sin distinguir mayusculas) -> 409
        send(post("/api/v1/auth/register"), null, register("COLLECTOR", "Otro", "productor.lurin@ejemplo.pe",
                PRODUCER_PROFILE)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));

        // Login con el correo
        send(post("/api/v1/auth/login"), null, "{\"username\":\"PRODUCTOR.LURIN@ejemplo.pe\",\"password\":\"Clave-Segura-1\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("OPERATOR"));

        // --- Perfil propio ---
        String profile = body(send(get("/api/v1/profile"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.registrationRole").value("PRODUCER"))
                .andExpect(jsonPath("$.participantType").value("PRODUCER"))
                .andExpect(jsonPath("$.capabilities[0]").value("PRODUCER"))
                .andExpect(jsonPath("$.email").value("productor.lurin@ejemplo.pe"))
                .andExpect(jsonPath("$.profile.documentNumber").value("45678912"))
                .andExpect(jsonPath("$.profile.mainProducts[1]").value("AVOCADO"))
                .andExpect(jsonPath("$.reputation").doesNotExist()));
        String pid = JsonPath.read(profile, "$.participantId");

        // Los datos privados no aparecen en el recurso de participantes
        String publicView = body(send(get("/api/v1/participants/" + pid), token, null).andExpect(status().isOk()));
        assertThat(publicView).doesNotContain("45678912").doesNotContain("987654321").doesNotContain("ejemplo.pe");

        // Editar: nombre y zona; el producto principal es obligatorio para el productor
        send(put("/api/v1/profile"), token, "{\"displayName\":\"Fundo Lurin SAC\",\"profile\":"
                + PRODUCER_PROFILE.replace("Valle de Lurin", "Lurin y Pachacamac") + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("Fundo Lurin SAC"))
                .andExpect(jsonPath("$.profile.operationZone").value("Lurin y Pachacamac"));
        send(put("/api/v1/profile"), token, "{\"displayName\":\"Fundo Lurin SAC\",\"profile\":"
                + PRODUCER_PROFILE.replace("[\"BANANA\",\"AVOCADO\"]", "[]") + "}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details[0].field").value("profile.mainProducts"));

        // --- Validaciones del registro ---
        // DNI con 7 digitos
        send(post("/api/v1/auth/register"), null, register("PRODUCER", "X", "x1@ejemplo.pe",
                PRODUCER_PROFILE.replace("45678912", "4567891"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("profile.documentNumber"));
        // Transportista sin vehiculo
        String carrierNoVehicle = "{\"documentType\":\"RUC\",\"documentNumber\":\"20123456789\",\"phone\":\"987654321\","
                + "\"location\":{\"description\":\"Callao\"},\"operationZone\":\"Lima - Callao\"}";
        String bad = body(send(post("/api/v1/auth/register"), null, register("CARRIER", "Transp", "t@ejemplo.pe",
                carrierNoVehicle)).andExpect(status().isBadRequest()));
        assertThat(bad).contains("profile.vehicleType").contains("profile.vehicleCapacity");
        // Transportista correcto
        String carrierOk = carrierNoVehicle.replace("\"operationZone\":\"Lima - Callao\"", "\"operationZone\":\"Lima - Callao\",\"vehicleType\":\"Camion pequeno\","
                        + "\"vehicleCapacity\":1000,\"vehicleCapacityUnit\":\"KG\"");
        String carrierToken = JsonPath.read(body(send(post("/api/v1/auth/register"), null,
                register("CARRIER", "Transportes Callao", "t@ejemplo.pe", carrierOk)).andExpect(status().isCreated())),
                "$.accessToken");
        send(get("/api/v1/profile"), carrierToken, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.capabilities[0]").value("CARRIER"))
                .andExpect(jsonPath("$.profile.vehicleCapacityUnit").value("KG"));
        // Contrasena corta, correo invalido
        send(post("/api/v1/auth/register"), null, register("PRODUCER", "X", "no-es-correo", PRODUCER_PROFILE)
                .replace("Clave-Segura-1", "123")).andExpect(status().isBadRequest());

        // --- Permisos ---
        send(get("/api/v1/profile"), null, null).andExpect(status().isUnauthorized());
        String admin = JsonPath.read(body(send(post("/api/v1/auth/login"), null,
                "{\"username\":\"admin.test\",\"password\":\"Admin-Test-2026\"}").andExpect(status().isOk())), "$.accessToken");
        send(get("/api/v1/profile"), admin, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PROFILE_REQUIRES_OPERATOR"));
        send(put("/api/v1/profile"), admin, "{}").andExpect(status().isForbidden());

        // El administrador puede deshabilitar una cuenta auto-registrada
        String users = body(send(get("/api/v1/users?size=100"), admin, null).andExpect(status().isOk()));
        java.util.List<String> ids = JsonPath.read(users, "$.content[?(@.username=='t@ejemplo.pe')].id");
        String userId = ids.get(0);
        send(post("/api/v1/users/" + userId + "/status"), admin, "{\"status\":\"DISABLED\"}").andExpect(status().isOk());
        send(get("/api/v1/profile"), carrierToken, null).andExpect(status().isUnauthorized());
    }
}
