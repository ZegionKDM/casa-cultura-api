package CasaCulturaAPI;

import CasaCulturaAPI.feature.pagos.service.PagoNotificationService;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

@Disabled("Requiere credenciales reales para ejecución manual")
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/CasaCultura",
        "spring.datasource.username=postgres",
        "spring.datasource.password=AQUI_VA_LA_CLAVE_BD",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
        "spring.mail.host=smtp.gmail.com",
        "spring.mail.port=587",
        "spring.mail.username=AQUI_VA_EL_CORREO",
        "spring.mail.password=AQUI_VA_LA_CLAVE_DE_SEGURIDAD",
        "spring.mail.properties.mail.smtp.auth=true",
        "spring.mail.properties.mail.smtp.starttls.enable=true",
        "app.mail.from=AQUI_VA_EL_CORREO"
})
class RealEmailNotificationLiveTest {

    @Autowired
    private PagoNotificationService pagoNotificationService;

    @Test
    void testEnviarNotificacionRealAHector() {
        System.out.println("==================================================================");
        System.out.println(">>> INICIANDO ENVÍO DE CORREO DE PRUEBA A HÉCTOR (inscripcionId = 4)...");
        boolean resultado = pagoNotificationService.notificarInscripcion(4L);
        System.out.println(">>> RESULTADO DEL ENVÍO notificarInscripcion(4): " + resultado);
        System.out.println("==================================================================");
        assertTrue(resultado, "El correo a Héctor debió haberse enviado exitosamente vía Gmail SMTP.");
    }

    @Test
    void testEnviarCorreoPruebaDirecto() {
        System.out.println("==================================================================");
        System.out.println(">>> INICIANDO ENVÍO DIRECTO DE PRUEBA A AQUI_VA_EL_CORREO_DESTINO...");
        Map<String, Object> resp = pagoNotificationService.enviarCorreoPrueba("AQUI_VA_EL_CORREO_DESTINO");
        System.out.println(">>> RESPUESTA DE PRUEBA DIRECTA: " + resp);
        System.out.println("==================================================================");
        assertTrue(Boolean.TRUE.equals(resp.get("exito")), "El correo directo debió haberse enviado exitosamente: " + resp.get("error"));
    }
}
