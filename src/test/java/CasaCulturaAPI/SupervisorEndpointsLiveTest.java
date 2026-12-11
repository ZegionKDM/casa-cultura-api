package CasaCulturaAPI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SupervisorEndpointsLiveTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testSupervisorEndpoints() throws Exception {
        String loginResponse = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombreUsuario":"supervisor","password":"Supervisor123!"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String marker = "\"token\":\"";
        int start = loginResponse.indexOf(marker) + marker.length();
        String token = loginResponse.substring(start, loginResponse.indexOf('"', start));

        String[] endpoints = {
                "/api/v1/alumnos",
                "/api/v1/docentes",
                "/api/v1/cursos",
                "/api/v1/ofertas",
                "/api/v1/grupos",
                "/api/v1/categorias-edad",
                "/api/v1/inscripciones",
                "/api/v1/pagos",
                "/api/v1/asistencias",
                "/api/v1/auth/usuarios",
                "/api/v1/roles",
                "/api/v1/horarios",
                "/api/v1/asignaciones-docentes",
                "/api/v1/auth/usuarios/sin-usuario",
                "/api/v1/configuracion/institucion",
                "/api/v1/reportes/asistencias/resumen"
        };

        for (String ep : endpoints) {
            var mvcResult = mockMvc.perform(get(ep).header("Authorization", "Bearer " + token)).andReturn();
            int statusCode = mvcResult.getResponse().getStatus();
            String content = mvcResult.getResponse().getContentAsString();
            System.out.println("TEST_ENDPOINT: " + ep + " -> " + statusCode + " | " + (content.length() > 100 ? content.substring(0, 100) : content));
            assertTrue(statusCode < 500, "ENDPOINT FAILED WITH 500: " + ep + " => " + content);
        }
    }
}
