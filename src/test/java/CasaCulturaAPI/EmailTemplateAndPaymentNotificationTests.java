package CasaCulturaAPI;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.CategoriaEdadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CursoRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.OfertaCursoRepository;
import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateConfig;
import CasaCulturaAPI.feature.configuracion.entity.EmailTemplateStyle;
import CasaCulturaAPI.feature.configuracion.repository.EmailTemplateConfigRepository;
import CasaCulturaAPI.feature.configuracion.service.EmailTemplateConfigService;
import CasaCulturaAPI.feature.inscripciones.dto.request.InscripcionRequest;
import CasaCulturaAPI.feature.inscripciones.dto.response.InscripcionResponse;
import CasaCulturaAPI.feature.inscripciones.service.EnrollmentService;
import CasaCulturaAPI.feature.pagos.dto.request.PagoRequest;
import CasaCulturaAPI.feature.pagos.dto.response.PagoResponse;
import CasaCulturaAPI.feature.pagos.repository.PagoRepository;
import CasaCulturaAPI.notification.EmailNotificationAdapter;
import CasaCulturaAPI.notification.EmailNotificationPort;
import CasaCulturaAPI.notification.template.EmailContentModel;
import CasaCulturaAPI.notification.template.EmailDetailRow;
import CasaCulturaAPI.notification.template.EmailTemplateRenderer;
import CasaCulturaAPI.notification.template.EmailTone;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Properties;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class EmailTemplateAndPaymentNotificationTests {

    private static final String PASSWORD = "Password123!";
    private static final Pattern EMOJI_PATTERN = Pattern.compile("[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}]");

    @Autowired MockMvc mockMvc;
    @Autowired EmailTemplateConfigRepository emailTemplateConfigRepository;
    @Autowired EmailTemplateConfigService emailTemplateConfigService;
    @Autowired EmailTemplateRenderer emailTemplateRenderer;
    @Autowired EnrollmentService enrollmentService;
    @Autowired PagoRepository pagoRepository;
    @Autowired UsuarioRepository usuarioRepository;
    @Autowired PersonaRepository personaRepository;
    @Autowired RolRepository rolRepository;
    @Autowired AlumnoRepository alumnoRepository;
    @Autowired CursoRepository cursoRepository;
    @Autowired CategoriaEdadRepository categoriaRepository;
    @Autowired OfertaCursoRepository ofertaRepository;
    @Autowired GrupoRepository grupoRepository;
    @Autowired PasswordEncoder passwordEncoder;

    @MockitoBean
    EmailNotificationPort emailNotificationPort;

    @BeforeEach
    void resetMocks() {
        reset(emailNotificationPort);
    }

    @Test
    void seedsDefaultEmailTemplateConfigAutomaticallyWhenEmpty() {
        emailTemplateConfigRepository.deleteAll();
        assertEquals(0, emailTemplateConfigRepository.count());

        var dto = emailTemplateConfigService.obtener();

        assertEquals(1, emailTemplateConfigRepository.count());
        assertEquals(EmailTemplateStyle.INSTITUCIONAL, dto.getTemplateStyle());
        assertEquals("Casa de la Cultura de Tlaxiaco", dto.getInstitutionName());
        assertFalse(dto.getFooterLegend().isBlank());
        assertFalse(dto.getContactInfo().isBlank());
        assertFalse(dto.getCopyrightText().isBlank());
    }

    @Test
    void endpointsRequireSuperAdminRoleAndValidatePayload() throws Exception {
        String superAdminToken = createUserAndLogin("SUPER_ADMIN");
        String supervisorToken = createUserAndLogin("SUPERVISOR");
        String docenteToken = createUserAndLogin("DOCENTE");
        String alumnoToken = createUserAndLogin("ALUMNO");

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/admin/config/email-template"))
                .andExpect(status().isUnauthorized());

        // Non-SuperAdmin roles -> 403
        for (String token : new String[]{supervisorToken, docenteToken, alumnoToken}) {
            mockMvc.perform(get("/api/admin/config/email-template")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());

            mockMvc.perform(put("/api/admin/config/email-template")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "templateStyle": "CLASICO",
                                      "institutionName": "Casa de la Cultura de Tlaxiaco",
                                      "footerLegend": "Aviso",
                                      "contactInfo": "Contacto",
                                      "copyrightText": "© 2026 Casa de la Cultura"
                                    }
                                    """))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/admin/config/email-template/test")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"prueba@tlaxiaco.gob.mx\"}"))
                    .andExpect(status().isForbidden());
        }

        // SUPER_ADMIN GET (both /api/... and /api/v1/...) -> 200
        mockMvc.perform(get("/api/admin/config/email-template")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.templateStyle").isNotEmpty());

        mockMvc.perform(get("/api/v1/admin/config/email-template")
                        .header("Authorization", "Bearer " + superAdminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // SUPER_ADMIN PUT with valid MODERNO config -> 200 & persisted
        mockMvc.perform(put("/api/admin/config/email-template")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "templateStyle": "MODERNO",
                                  "institutionName": "Casa de la Cultura Tlaxiaco Oficial",
                                  "footerLegend": "Mensaje automático oficial. No responder.",
                                  "contactInfo": "Calle Fray Lucero #1 | Tel. 953 552 0214",
                                  "copyrightText": "© 2026 Casa de la Cultura • Tlaxiaco, Oaxaca"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.templateStyle").value("MODERNO"))
                .andExpect(jsonPath("$.data.institutionName").value("Casa de la Cultura Tlaxiaco Oficial"));

        // SUPER_ADMIN POST /test -> 200 and dispatches HTML email with updated MODERNO config
        mockMvc.perform(post("/api/admin/config/email-template/test")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin.test@tlaxiaco.gob.mx\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.templateStyle").value("MODERNO"));

        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailNotificationPort, times(1))
                .sendHtml(eq("admin.test@tlaxiaco.gob.mx"), anyString(), htmlCaptor.capture(), anyString());

        String html = htmlCaptor.getValue();
        assertTrue(html.contains("#0F172A"), "Debe aplicar la paleta MODERNO");
        assertTrue(html.contains("Casa de la Cultura Tlaxiaco Oficial"));
        assertTrue(html.contains("Mensaje automático oficial. No responder."));
        assertFalse(EMOJI_PATTERN.matcher(html).find(), "El HTML del correo no debe contener emojis");

        // Invalid enum -> 400
        mockMvc.perform(put("/api/admin/config/email-template")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "templateStyle": "DESCONOCIDO",
                                  "institutionName": "Casa",
                                  "footerLegend": "Aviso",
                                  "contactInfo": "Contacto",
                                  "copyrightText": "© 2026"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Invalid test email -> 400
        mockMvc.perform(post("/api/admin/config/email-template/test")
                        .header("Authorization", "Bearer " + superAdminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"correo-invalido\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rendersAllFourTemplateStylesWithInlineCssEscapingAndNoEmojis() {
        EmailContentModel model = EmailContentModel.builder()
                .bannerTitle("Comprobante de Pago")
                .statusBadge("PAGO CONFIRMADO")
                .tone(EmailTone.SUCCESS)
                .recipientName("María <script>alert(1)</script> López")
                .introMessage("Gracias por tu pago.")
                .highlightLabel("Monto Pagado")
                .highlightValue("$500.00 MXN")
                .detailRow(new EmailDetailRow("Taller / Grupo", "Pintura Infantil - Grupo A"))
                .detailRow(new EmailDetailRow("Folio / Referencia", "PAG-2026-000042"))
                .closingNote("Consulta tu historial en el Portal del Alumno.")
                .build();

        String[] expectedColors = {"#7A1B33", "#263B5E", "#111827", "#0F172A"};
        EmailTemplateStyle[] styles = {
                EmailTemplateStyle.INSTITUCIONAL,
                EmailTemplateStyle.CLASICO,
                EmailTemplateStyle.MINIMALISTA,
                EmailTemplateStyle.MODERNO
        };

        for (int i = 0; i < styles.length; i++) {
            EmailTemplateConfig config = EmailTemplateConfig.builder()
                    .templateStyle(styles[i])
                    .institutionName("Casa de la Cultura de Tlaxiaco")
                    .footerLegend("Leyenda institucional editable.")
                    .contactInfo("Tel. 953 552 0214")
                    .copyrightText("© 2026 Casa de la Cultura • Heroica Ciudad de Tlaxiaco, Oaxaca")
                    .build();

            String html = emailTemplateRenderer.renderHtml(model, config);
            String plainText = emailTemplateRenderer.renderPlainText(model, config);

            assertTrue(html.contains(expectedColors[i]), "Falta color del tema " + styles[i]);
            assertTrue(html.contains("Hola Mar"), "Debe contener saludo personalizado");
            assertFalse(html.contains("<script>"), "Debe escapar HTML malicioso");
            assertTrue(html.contains("$500.00 MXN"));
            assertTrue(html.contains("PAG-2026-000042"));
            assertTrue(html.contains("Leyenda institucional editable."));
            assertTrue(html.contains("Tel. 953 552 0214"));
            assertTrue(html.contains("© 2026 Casa de la Cultura"));
            assertFalse(EMOJI_PATTERN.matcher(html).find(), "No debe haber emojis en HTML para " + styles[i]);
            assertFalse(EMOJI_PATTERN.matcher(plainText).find(), "No debe haber emojis en texto plano para " + styles[i]);
        }
    }

    @Test
    void sendsPaymentConfirmationEmailAutomaticallyOnPaidRegistrationAndStatusTransition() {
        Alumno alumno = createStudent("PAY-EMAIL-" + System.nanoTime(), "alumno.pago@tlaxiaco.gob.mx");
        Grupo grupo = createGroup("GUITARRA-" + System.nanoTime());
        InscripcionResponse insc = enrollmentService.inscribir(InscripcionRequest.builder()
                .alumnoId(alumno.getId()).grupoId(grupo.getId()).build());

        // 1. Register directly as PAGADO -> sends HTML confirmation asynchronously
        PagoRequest paidRequest = new PagoRequest();
        paidRequest.setInscripcionId(insc.getId());
        paidRequest.setTipoPago(TipoPago.INSCRIPCION);
        paidRequest.setPeriodo("2026-A");
        paidRequest.setMonto(500.0);
        paidRequest.setEstado(EstadoPago.PAGADO);
        paidRequest.setMetodoPago("Transferencia Bancaria");
        paidRequest.setReferencia("REF-2026-8899");

        PagoResponse paid = enrollmentService.registrarPago(paidRequest);
        assertEquals("Transferencia Bancaria", paid.getMetodoPago());
        assertEquals("REF-2026-8899", paid.getReferencia());

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> textCaptor = ArgumentCaptor.forClass(String.class);

        verify(emailNotificationPort, timeout(3000).times(1))
                .sendHtml(eq("alumno.pago@tlaxiaco.gob.mx"), subjectCaptor.capture(), htmlCaptor.capture(), textCaptor.capture());

        assertTrue(subjectCaptor.getValue().contains("Confirmación de Pago"));
        String html = htmlCaptor.getValue();
        assertTrue(html.contains("Hola Alumno Prueba,"));
        assertTrue(html.contains("$500.00 MXN"));
        assertTrue(html.contains("REF-2026-8899"));
        assertTrue(html.contains("Transferencia Bancaria"));
        assertTrue(html.contains("Cuota de Inscripción"));
        assertTrue(html.contains("Portal del Alumno"));
        assertFalse(EMOJI_PATTERN.matcher(html).find());

        // 2. Register as PENDIENTE -> does NOT trigger confirmation email
        reset(emailNotificationPort);
        PagoRequest pendingRequest = new PagoRequest();
        pendingRequest.setInscripcionId(insc.getId());
        pendingRequest.setTipoPago(TipoPago.MENSUALIDAD);
        pendingRequest.setPeriodo("2026-05");
        pendingRequest.setMonto(400.0);
        pendingRequest.setEstado(EstadoPago.PENDIENTE);
        PagoResponse pending = enrollmentService.registrarPago(pendingRequest);

        verify(emailNotificationPort, after(400).never())
                .sendHtml(anyString(), anyString(), anyString(), anyString());

        // 3. Transition PENDIENTE -> PAGADO -> triggers confirmation email
        enrollmentService.actualizarEstadoPago(pending.getId(), EstadoPago.PAGADO);
        verify(emailNotificationPort, timeout(3000).times(1))
                .sendHtml(eq("alumno.pago@tlaxiaco.gob.mx"), anyString(), htmlCaptor.capture(), anyString());
        assertTrue(htmlCaptor.getValue().contains("$400.00 MXN"));
        assertTrue(htmlCaptor.getValue().contains("Efectivo / Ventanilla"));
    }

    @Test
    void smtpFailureDoesNotRollbackOrBlockPaymentRegistration() {
        doThrow(new RuntimeException("SMTP temporalmente no disponible"))
                .when(emailNotificationPort).sendHtml(anyString(), anyString(), anyString(), anyString());

        Alumno alumno = createStudent("PAY-FAILSAFE-" + System.nanoTime(), "smtp.fail@tlaxiaco.gob.mx");
        Grupo grupo = createGroup("DANZA-" + System.nanoTime());
        InscripcionResponse insc = enrollmentService.inscribir(InscripcionRequest.builder()
                .alumnoId(alumno.getId()).grupoId(grupo.getId()).build());

        PagoRequest request = new PagoRequest();
        request.setInscripcionId(insc.getId());
        request.setTipoPago(TipoPago.MENSUALIDAD);
        request.setPeriodo("2026-06");
        request.setMonto(400.0);
        request.setEstado(EstadoPago.PAGADO);

        PagoResponse saved = assertDoesNotThrow(() -> enrollmentService.registrarPago(request));
        assertNotNull(saved.getId());
        assertTrue(pagoRepository.existsById(saved.getId()), "El pago debe quedar persistido aunque falle SMTP");
        verify(emailNotificationPort, timeout(3000).times(1))
                .sendHtml(eq("smtp.fail@tlaxiaco.gob.mx"), anyString(), anyString(), anyString());
    }

    @Test
    void studentWithoutEmailDoesNotAttemptToSendConfirmationEmail() {
        Alumno alumno = createStudent("PAY-NOEMAIL-" + System.nanoTime(), null);
        Grupo grupo = createGroup("TEATRO-" + System.nanoTime());
        InscripcionResponse insc = enrollmentService.inscribir(InscripcionRequest.builder()
                .alumnoId(alumno.getId()).grupoId(grupo.getId()).build());

        PagoRequest request = new PagoRequest();
        request.setInscripcionId(insc.getId());
        request.setTipoPago(TipoPago.INSCRIPCION);
        request.setMonto(500.0);
        request.setEstado(EstadoPago.PAGADO);

        PagoResponse saved = enrollmentService.registrarPago(request);
        assertNotNull(saved.getId());
        verify(emailNotificationPort, after(400).never())
                .sendHtml(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void emailNotificationAdapterBuildsUtf8HtmlMimeMessage() throws Exception {
        JavaMailSender mockMailSender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(mockMailSender.createMimeMessage()).thenReturn(mimeMessage);

        EmailNotificationAdapter adapter = new EmailNotificationAdapter(mockMailSender);
        adapter.sendHtml("dest@tlaxiaco.gob.mx", "Asunto Prueba", "<html><body><h1>Hola</h1></body></html>", "Hola");

        verify(mockMailSender, times(1)).send(mimeMessage);
        assertEquals("Asunto Prueba", mimeMessage.getSubject());
    }

    private String createUserAndLogin(String roleName) throws Exception {
        String suffix = String.valueOf(System.nanoTime());
        Rol role = rolRepository.findByNombre(roleName)
                .orElseGet(() -> rolRepository.save(Rol.builder().nombre(roleName).build()));
        Persona person = personaRepository.save(Persona.builder()
                .nombre(roleName).apellidoPaterno(suffix).correo(roleName.toLowerCase() + suffix + "@tlaxiaco.gob.mx").build());
        String username = roleName.toLowerCase() + "-" + suffix;
        usuarioRepository.save(Usuario.builder()
                .persona(person)
                .rol(role)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .estado(EstadoRegistro.ACTIVO)
                .build());

        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombreUsuario":"%s","password":"%s"}
                                """.formatted(username, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String marker = "\"token\":\"";
        int start = response.indexOf(marker) + marker.length();
        return response.substring(start, response.indexOf('"', start));
    }

    private Alumno createStudent(String matricula, String email) {
        String safeMatricula = matricula.length() > 30 ? matricula.substring(0, 30) : matricula;
        Persona persona = personaRepository.save(Persona.builder()
                .nombre("Alumno").apellidoPaterno("Prueba").correo(email).build());
        return alumnoRepository.save(Alumno.builder()
                .persona(persona)
                .matricula(safeMatricula)
                .qrCredentialHash(CasaCulturaAPI.util.CredentialHash.sha256(safeMatricula))
                .build());
    }

    private Grupo createGroup(String name) {
        Curso curso = cursoRepository.save(Curso.builder().nombre(name + "-CURSO").build());
        CategoriaEdad categoria = categoriaRepository.save(CategoriaEdad.builder()
                .nombre(name + "-CAT").build());
        OfertaCurso oferta = ofertaRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo("Regular")
                .fechaInicio(LocalDate.now())
                .fechaFin(LocalDate.now().plusMonths(3))
                .build());
        return grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(categoria)
                .nombreGrupo(name)
                .build());
    }
}
