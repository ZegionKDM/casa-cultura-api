package CasaCulturaAPI.config;

import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.shared.entity.EstadoRegistro;
import CasaCulturaAPI.shared.entity.Persona;
import CasaCulturaAPI.shared.entity.Rol;
import CasaCulturaAPI.shared.entity.Usuario;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class InitialAdminInitializer {
    private final UsuarioRepository usuarioRepository;
    private final PersonaRepository personaRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;

    @Bean
    @Order(1)
    CommandLineRunner createInitialAdmin(
            @Value("${initial-admin.username:${INITIAL_ADMIN_USER:${INITIAL_ADMIN_USERNAME:}}}") String username,
            @Value("${initial-admin.password:${INITIAL_ADMIN_PASSWORD:}}") String password) {
        return args -> {
            // 1. Garantizar los 4 roles base del sistema en producción
            Rol superAdminRole = findOrCreateRole("SUPER_ADMIN", "Super Administrador del sistema con control total");
            findOrCreateRole("SUPERVISOR", "Supervisor de inscripciones, asistencias y reportes");
            findOrCreateRole("DOCENTE", "Docente e instructor de cursos y talleres");
            findOrCreateRole("ALUMNO", "Alumno / estudiante inscrito en cursos y talleres");

            // 2. Crear un único Super Administrador inicial si no existe ninguno todavía
            if (username == null || username.isBlank() || password == null || password.isBlank()) {
                return;
            }
            if (usuarioRepository.existsByRolNombreIgnoreCase("SUPER_ADMIN")
                    || usuarioRepository.existsByNombreUsuarioIgnoreCase(username.trim())) {
                return;
            }
            if (password.length() < 8) {
                throw new IllegalArgumentException("initial-admin.password debe tener al menos 8 caracteres.");
            }

            Persona person = personaRepository.save(Persona.builder()
                    .nombre("Administrador")
                    .apellidoPaterno("Inicial")
                    .build());
            usuarioRepository.save(Usuario.builder()
                    .persona(person)
                    .rol(superAdminRole)
                    .nombreUsuario(username.trim())
                    .passwordHash(passwordEncoder.encode(password))
                    .estado(EstadoRegistro.ACTIVO)
                    .debeCambiarPassword(true)
                    .build());
            log.info("Super Administrador inicial creado: {} (cambio de contraseña obligatorio habilitado)", username.trim());
        };
    }

    private Rol findOrCreateRole(String nombre, String descripcion) {
        return rolRepository.findByNombre(nombre)
                .orElseGet(() -> rolRepository.save(Rol.builder()
                        .nombre(nombre)
                        .descripcion(descripcion)
                        .build()));
    }
}
