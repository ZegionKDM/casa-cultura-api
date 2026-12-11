package CasaCulturaAPI.feature.auth.service;

import CasaCulturaAPI.feature.auth.dto.request.CrearUsuarioDirectoRequest;
import CasaCulturaAPI.feature.auth.dto.request.UsuarioRequest;
import CasaCulturaAPI.feature.auth.dto.request.UsuarioUpdateRequest;
import CasaCulturaAPI.feature.auth.dto.request.PasswordChangeRequest;
import CasaCulturaAPI.feature.auth.dto.request.PasswordResetRequest;
import CasaCulturaAPI.feature.auth.dto.response.UsuarioResponse;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.shared.repository.*;
import CasaCulturaAPI.feature.alumnos.repository.*;
import CasaCulturaAPI.feature.asistencias.repository.*;
import CasaCulturaAPI.feature.auth.repository.*;
import CasaCulturaAPI.feature.catalogo.repository.*;
import CasaCulturaAPI.feature.docentes.repository.*;
import CasaCulturaAPI.feature.inscripciones.repository.*;
import CasaCulturaAPI.feature.pagos.repository.*;
import CasaCulturaAPI.util.CredentialHash;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class UsuarioAccountServiceImpl implements UsuarioAccountService {
    private static final Pattern MATRICULA_PATTERN = Pattern.compile("^ALU-(\\d{4})-(\\d+)$", Pattern.CASE_INSENSITIVE);

    private final UsuarioRepository usuarioRepository;
    private final PersonaRepository personaRepository;
    private final RolRepository rolRepository;
    private final DocenteRepository docenteRepository;
    private final AlumnoRepository alumnoRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public UsuarioResponse crear(UsuarioRequest request) {
        String username = request.getNombreUsuario().trim();
        if (usuarioRepository.existsByNombreUsuarioIgnoreCase(username)) {
            throw new IllegalArgumentException("El nombre de usuario ya está registrado.");
        }
        Rol rol = rolRepository.findById(request.getRolId())
                .orElseThrow(() -> new ResourceNotFoundException("Rol no encontrado."));

        Persona persona;
        if (request.getPersonaId() != null) {
            persona = personaRepository.findById(request.getPersonaId())
                    .orElseThrow(() -> new ResourceNotFoundException("Persona no encontrada."));
            if (usuarioRepository.existsByPersonaId(persona.getId())) {
                throw new IllegalArgumentException("Esta persona ya cuenta con un usuario creado en el sistema.");
            }
            if (request.getFotoUrl() != null && !request.getFotoUrl().isBlank()) {
                persona.setFotoUrl(request.getFotoUrl().trim());
                persona = personaRepository.save(persona);
            }
        } else {
            if (request.getNombre() == null || request.getNombre().isBlank()) {
                throw new IllegalArgumentException("El nombre de la persona es obligatorio.");
            }
            if (request.getApellidoPaterno() == null || request.getApellidoPaterno().isBlank()) {
                throw new IllegalArgumentException("El apellido paterno es obligatorio.");
            }
            persona = personaRepository.save(Persona.builder()
                    .nombre(request.getNombre().trim())
                    .apellidoPaterno(request.getApellidoPaterno().trim())
                    .apellidoMaterno(request.getApellidoMaterno() != null && !request.getApellidoMaterno().isBlank()
                            ? request.getApellidoMaterno().trim() : null)
                    .fechaNacimiento(request.getFechaNacimiento())
                    .correo(request.getCorreo() != null && !request.getCorreo().isBlank()
                            ? request.getCorreo().trim() : null)
                    .telefono(request.getTelefono() != null && !request.getTelefono().isBlank()
                            ? request.getTelefono().trim() : null)
                    .direccion(request.getDireccion() != null && !request.getDireccion().isBlank()
                            ? request.getDireccion().trim() : null)
                    .fotoUrl(request.getFotoUrl() != null && !request.getFotoUrl().isBlank()
                            ? request.getFotoUrl().trim() : null)
                    .build());
        }

        // Si se crea un usuario con rol DOCENTE o ALUMNO y no cuenta con perfil, se inicializa automáticamente
        if ("DOCENTE".equalsIgnoreCase(rol.getNombre())) {
            if (docenteRepository.findByPersonaId(persona.getId()).isEmpty()) {
                long seq = 1;
                String codigo = String.format("DOC-%03d", seq);
                while (docenteRepository.existsByCodigoIgnoreCase(codigo)) {
                    seq++;
                    codigo = String.format("DOC-%03d", seq);
                }
                docenteRepository.save(Docente.builder()
                        .persona(persona)
                        .codigo(codigo)
                        .especialidad("General")
                        .estado(EstadoRegistro.ACTIVO)
                        .build());
            }
        } else if ("ALUMNO".equalsIgnoreCase(rol.getNombre())) {
            if (alumnoRepository.findByPersonaId(persona.getId()).isEmpty()) {
                String matricula = request.getMatricula() != null && !request.getMatricula().isBlank()
                        ? request.getMatricula().trim()
                        : calcularSiguienteMatriculaAlumno();
                if (alumnoRepository.existsByMatriculaIgnoreCase(matricula)) {
                    matricula = calcularSiguienteMatriculaAlumno();
                }
                String credential = UUID.randomUUID().toString();
                alumnoRepository.save(Alumno.builder()
                        .persona(persona)
                        .matricula(matricula)
                        .qrCredentialHash(CredentialHash.sha256(credential))
                        .estado(EstadoRegistro.ACTIVO)
                        .build());
            }
        }

        boolean mustChange = request.getDebeCambiarPassword() != null
                ? request.getDebeCambiarPassword()
                : true;

        Usuario usuario = usuarioRepository.save(Usuario.builder()
                .persona(persona)
                .rol(rol)
                .nombreUsuario(username)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .debeCambiarPassword(mustChange)
                .build());
        return toResponse(usuario);
    }

    @Override
    @Transactional
    public UsuarioResponse actualizar(Long id, UsuarioUpdateRequest request) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado con ID: " + id));

        if (request.getRolId() != null && !request.getRolId().equals(usuario.getRol().getId())) {
            Rol nuevoRol = rolRepository.findById(request.getRolId())
                    .orElseThrow(() -> new ResourceNotFoundException("Rol no encontrado con ID: " + request.getRolId()));
            usuario.setRol(nuevoRol);
        }

        if (request.getEstado() != null && !request.getEstado().isBlank()) {
            try {
                usuario.setEstado(EstadoRegistro.valueOf(request.getEstado().trim().toUpperCase()));
            } catch (IllegalArgumentException ignored) {}
        }

        if (request.getPassword() != null && !request.getPassword().isBlank()) {
            if (request.getPassword().length() < 8) {
                throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres.");
            }
            usuario.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        }

        Persona persona = usuario.getPersona();
        if (persona != null) {
            if (request.getNombre() != null && !request.getNombre().isBlank()) {
                persona.setNombre(request.getNombre().trim());
            }
            if (request.getApellidoPaterno() != null && !request.getApellidoPaterno().isBlank()) {
                persona.setApellidoPaterno(request.getApellidoPaterno().trim());
            }
            if (request.getApellidoMaterno() != null) {
                persona.setApellidoMaterno(request.getApellidoMaterno().trim().isEmpty() ? null : request.getApellidoMaterno().trim());
            }
            if (request.getFechaNacimiento() != null) {
                persona.setFechaNacimiento(request.getFechaNacimiento());
            }
            if (request.getCorreo() != null) {
                persona.setCorreo(request.getCorreo().trim().isEmpty() ? null : request.getCorreo().trim());
            }
            if (request.getTelefono() != null) {
                persona.setTelefono(request.getTelefono().trim().isEmpty() ? null : request.getTelefono().trim());
            }
            if (request.getDireccion() != null) {
                persona.setDireccion(request.getDireccion().trim().isEmpty() ? null : request.getDireccion().trim());
            }
            if (request.getFotoUrl() != null) {
                persona.setFotoUrl(request.getFotoUrl().trim().isEmpty() ? null : request.getFotoUrl().trim());
            }
            personaRepository.save(persona);

            if (request.getMatricula() != null && !request.getMatricula().isBlank()) {
                alumnoRepository.findByPersonaId(persona.getId()).ifPresent(alumno -> {
                    if (!request.getMatricula().trim().equalsIgnoreCase(alumno.getMatricula())) {
                        if (alumnoRepository.existsByMatriculaIgnoreCase(request.getMatricula().trim())) {
                            throw new IllegalArgumentException("La matrícula ya está asignada a otro alumno.");
                        }
                        alumno.setMatricula(request.getMatricula().trim());
                        alumnoRepository.save(alumno);
                    }
                });
            }
        }

        usuario = usuarioRepository.save(usuario);
        return toResponse(usuario);
    }

    @Override
    @Transactional(readOnly = true)
    public UsuarioResponse obtenerPorNombre(String nombreUsuario) {
        return usuarioRepository.findByNombreUsuario(nombreUsuario).map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
    }

    @Override
    @Transactional(readOnly = true)
    public List<UsuarioResponse> listar() {
        return usuarioRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional
    public void desactivar(Long id) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        usuario.setEstado(EstadoRegistro.INACTIVO);
        usuarioRepository.save(usuario);
    }

    @Override
    @Transactional
    public void cambiarPassword(String nombreUsuario, PasswordChangeRequest request) {
        Usuario usuario = usuarioRepository.findByNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        if (!passwordEncoder.matches(request.getPasswordActual(), usuario.getPasswordHash())) {
            throw new IllegalArgumentException("Contraseña actual incorrecta.");
        }
        if (request.getPasswordNueva() == null || request.getPasswordNueva().length() < 8) {
            throw new IllegalArgumentException("La nueva contraseña debe tener al menos 8 caracteres.");
        }
        if (passwordEncoder.matches(request.getPasswordNueva(), usuario.getPasswordHash())) {
            throw new IllegalArgumentException("La nueva contraseña debe ser diferente a la contraseña actual.");
        }
        usuario.setPasswordHash(passwordEncoder.encode(request.getPasswordNueva()));
        usuario.setDebeCambiarPassword(false);
        usuarioRepository.save(usuario);
    }

    @Override
    @Transactional
    public void resetPassword(Long id, PasswordResetRequest request) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        usuario.setPasswordHash(passwordEncoder.encode(request.getPasswordNueva()));
        usuario.setDebeCambiarPassword(true);
        usuarioRepository.save(usuario);
    }

    @Override
    @Transactional
    public UsuarioResponse crearUsuarioParaAlumno(Long alumnoId, CrearUsuarioDirectoRequest request) {
        Alumno alumno = alumnoRepository.findById(alumnoId)
                .orElseThrow(() -> new ResourceNotFoundException("Alumno no encontrado con ID: " + alumnoId));

        if (usuarioRepository.findByPersonaId(alumno.getPersona().getId()).isPresent()) {
            throw new IllegalArgumentException("Este alumno ya cuenta con un usuario creado en el sistema.");
        }

        String rawUsername = request != null && request.getNombreUsuario() != null && !request.getNombreUsuario().isBlank()
                ? request.getNombreUsuario().trim()
                : alumno.getMatricula();

        String finalUsername = rawUsername;
        int suffix = 1;
        while (usuarioRepository.existsByNombreUsuarioIgnoreCase(finalUsername)) {
            finalUsername = rawUsername + "_" + suffix++;
        }

        String rawPassword = request != null && request.getPassword() != null && !request.getPassword().isBlank()
                ? request.getPassword().trim()
                : "Alumno123!";

        if (rawPassword.length() < 8) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres.");
        }

        Rol rol = rolRepository.findByNombre("ALUMNO")
                .orElseThrow(() -> new ResourceNotFoundException("Rol ALUMNO no encontrado en el sistema."));

        Usuario usuario = usuarioRepository.save(Usuario.builder()
                .persona(alumno.getPersona())
                .rol(rol)
                .nombreUsuario(finalUsername)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .debeCambiarPassword(true)
                .estado(EstadoRegistro.ACTIVO)
                .build());

        return toResponse(usuario);
    }

    @Override
    @Transactional
    public UsuarioResponse crearUsuarioParaDocente(Long docenteId, CrearUsuarioDirectoRequest request) {
        Docente docente = docenteRepository.findById(docenteId)
                .orElseThrow(() -> new ResourceNotFoundException("Docente no encontrado con ID: " + docenteId));

        Optional<Usuario> existingOpt = usuarioRepository.findByPersonaId(docente.getPersona().getId());
        if (existingOpt.isPresent() && existingOpt.get().getEstado() == EstadoRegistro.ACTIVO) {
            throw new IllegalArgumentException("Este docente ya cuenta con un usuario creado en el sistema.");
        }

        String rawUsername;
        if (request != null && request.getNombreUsuario() != null && !request.getNombreUsuario().isBlank()) {
            rawUsername = request.getNombreUsuario().trim();
        } else {
            String cleanName = normalizeUsernamePart(docente.getPersona().getNombre().trim().split("\\s+")[0]);
            String cleanSurname = normalizeUsernamePart(docente.getPersona().getApellidoPaterno());
            rawUsername = "docente." + (cleanName.isEmpty() ? "prof" : cleanName) + "." + (cleanSurname.isEmpty() ? "user" : cleanSurname);
        }

        String finalUsername = rawUsername;
        int suffix = 1;
        while (usuarioRepository.existsByNombreUsuarioIgnoreCase(finalUsername)) {
            finalUsername = rawUsername + "_" + suffix++;
        }

        String rawPassword = request != null && request.getPassword() != null && !request.getPassword().isBlank()
                ? request.getPassword().trim()
                : "Docente123!";

        if (rawPassword.length() < 8) {
            throw new IllegalArgumentException("La contraseña debe tener al menos 8 caracteres.");
        }

        Rol rol = rolRepository.findByNombre("DOCENTE")
                .orElseThrow(() -> new ResourceNotFoundException("Rol DOCENTE no encontrado en el sistema."));

        if (existingOpt.isPresent()) {
            Usuario existing = existingOpt.get();
            if (!existing.getNombreUsuario().equalsIgnoreCase(rawUsername)) {
                existing.setNombreUsuario(finalUsername);
            }
            existing.setRol(rol);
            existing.setPasswordHash(passwordEncoder.encode(rawPassword));
            existing.setDebeCambiarPassword(true);
            existing.setEstado(EstadoRegistro.ACTIVO);
            return toResponse(usuarioRepository.save(existing));
        }

        Usuario usuario = usuarioRepository.save(Usuario.builder()
                .persona(docente.getPersona())
                .rol(rol)
                .nombreUsuario(finalUsername)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .debeCambiarPassword(true)
                .estado(EstadoRegistro.ACTIVO)
                .build());

        return toResponse(usuario);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> listarPersonasSinUsuario() {
        List<Alumno> alumnosSinUsuario = alumnoRepository.findAlumnosSinUsuarioConPersona(EstadoRegistro.ACTIVO);
        List<Docente> docentesSinUsuario = docenteRepository.findDocentesSinUsuarioConPersona(EstadoRegistro.ACTIVO);

        List<Map<String, Object>> listaAlumnos = alumnosSinUsuario.stream().map(a -> {
            Map<String, Object> map = new HashMap<>();
            map.put("id", a.getId());
            map.put("matricula", a.getMatricula());
            map.put("personaId", a.getPersona().getId());
            map.put("nombre", a.getPersona().getNombre());
            map.put("apellidoPaterno", a.getPersona().getApellidoPaterno());
            map.put("apellidoMaterno", a.getPersona().getApellidoMaterno());
            map.put("correo", a.getPersona().getCorreo());
            map.put("telefono", a.getPersona().getTelefono());
            map.put("tipo", "ALUMNO");
            return map;
        }).toList();

        List<Map<String, Object>> listaDocentes = docentesSinUsuario.stream().map(d -> {
            Map<String, Object> map = new HashMap<>();
            map.put("id", d.getId());
            map.put("codigo", d.getCodigo());
            map.put("especialidad", d.getEspecialidad());
            map.put("personaId", d.getPersona().getId());
            map.put("nombre", d.getPersona().getNombre());
            map.put("apellidoPaterno", d.getPersona().getApellidoPaterno());
            map.put("apellidoMaterno", d.getPersona().getApellidoMaterno());
            map.put("correo", d.getPersona().getCorreo());
            map.put("telefono", d.getPersona().getTelefono());
            map.put("tipo", "DOCENTE");
            return map;
        }).toList();

        Map<String, Object> resp = new HashMap<>();
        resp.put("total", listaAlumnos.size() + listaDocentes.size());
        resp.put("alumnos", listaAlumnos);
        resp.put("docentes", listaDocentes);
        return resp;
    }

    private String calcularSiguienteMatriculaAlumno() {
        int currentYear = LocalDate.now().getYear();
        long maxSeq = 0;
        for (Alumno existing : alumnoRepository.findAll()) {
            String mat = existing.getMatricula();
            if (mat == null || mat.isBlank()) {
                continue;
            }
            Matcher matcher = MATRICULA_PATTERN.matcher(mat.trim());
            if (matcher.matches()) {
                try {
                    if (Integer.parseInt(matcher.group(1)) == currentYear) {
                        long seq = Long.parseLong(matcher.group(2));
                        if (seq > maxSeq) {
                            maxSeq = seq;
                        }
                    }
                } catch (NumberFormatException ignored) {
                    // Ignorar formatos atípicos
                }
            }
        }
        long nextSeq = maxSeq + 1;
        String candidate = String.format("ALU-%d-%04d", currentYear, nextSeq);
        while (alumnoRepository.existsByMatriculaIgnoreCase(candidate)) {
            nextSeq++;
            candidate = String.format("ALU-%d-%04d", currentYear, nextSeq);
        }
        return candidate;
    }

    private String normalizeUsernamePart(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String normalized = Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{InCombiningDiacriticalMarks}+", "").replaceAll("[^a-z0-9]", "");
    }

    private UsuarioResponse toResponse(Usuario x) {
        Persona p = x.getPersona();
        UsuarioResponse.PersonaDto personaDto = null;
        if (p != null) {
            personaDto = UsuarioResponse.PersonaDto.builder()
                    .id(p.getId())
                    .nombre(p.getNombre())
                    .apellidoPaterno(p.getApellidoPaterno())
                    .apellidoMaterno(p.getApellidoMaterno())
                    .correo(p.getCorreo())
                    .telefono(p.getTelefono())
                    .fotoUrl(p.getFotoUrl())
                    .build();
        }

        boolean mustChange = Boolean.TRUE.equals(x.getDebeCambiarPassword());
        return UsuarioResponse.builder()
                .id(x.getId())
                .personaId(p != null ? p.getId() : null)
                .rolId(x.getRol().getId())
                .rol(x.getRol().getNombre())
                .nombreUsuario(x.getNombreUsuario())
                .estado(x.getEstado())
                .debeCambiarPassword(mustChange)
                .mustChangePassword(mustChange)
                .nombre(p != null ? p.getNombre() : null)
                .apellidoPaterno(p != null ? p.getApellidoPaterno() : null)
                .apellidoMaterno(p != null ? p.getApellidoMaterno() : null)
                .correo(p != null ? p.getCorreo() : null)
                .telefono(p != null ? p.getTelefono() : null)
                .fotoUrl(p != null ? p.getFotoUrl() : null)
                .persona(personaDto)
                .build();
    }
}
