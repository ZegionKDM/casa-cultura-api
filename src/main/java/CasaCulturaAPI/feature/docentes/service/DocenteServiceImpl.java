package CasaCulturaAPI.feature.docentes.service;

import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.bitacora.service.BitacoraService;
import CasaCulturaAPI.feature.docentes.dto.request.DocenteRequest;
import CasaCulturaAPI.feature.docentes.dto.response.DocenteResponse;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.docentes.repository.AsignacionDocenteRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DocenteServiceImpl implements DocenteService {
    private final DocenteRepository docenteRepository;
    private final PersonaRepository personaRepository;
    private final AsignacionDocenteRepository asignacionDocenteRepository;
    private final GrupoRepository grupoRepository;
    private final UsuarioRepository usuarioRepository;
    private final BitacoraService bitacoraService;

    @PostConstruct
    @Transactional
    public void inicializarCodigosDocentesExistentes() {
        List<Docente> docentes = docenteRepository.findAll();
        for (Docente d : docentes) {
            if (d.getCodigo() == null || d.getCodigo().isBlank()) {
                String candidate = generarCodigoDocenteUnico();
                d.setCodigo(candidate);
                docenteRepository.save(d);
            }
        }
    }

    @Override @Transactional
    public DocenteResponse crear(DocenteRequest request) {
        // La identificación se genera SIEMPRE de forma automática
        // reutilizando el primer identificador numérico libre (ej. DOC-001, DOC-002, etc.)
        String codigo = generarCodigoDocenteUnico();

        Persona persona = personaRepository.save(Persona.builder()
                .nombre(request.getNombre())
                .apellidoPaterno(request.getApellidoPaterno())
                .apellidoMaterno(request.getApellidoMaterno())
                .telefono(request.getTelefono())
                .direccion(request.getDireccion())
                .correo(request.getCorreo())
                .fotoUrl(request.getFotoUrl())
                .build());

        Docente saved = docenteRepository.save(Docente.builder()
                .persona(persona)
                .codigo(codigo)
                .especialidad(request.getEspecialidad())
                .build());

        String nombreCompleto = formatNombreDocente(persona);
        Map<String, Object> detalles = new LinkedHashMap<>();
        detalles.put("codigo", saved.getCodigo());
        detalles.put("nombreCompleto", nombreCompleto);
        detalles.put("especialidad", saved.getEspecialidad());
        detalles.put("correo", persona.getCorreo());
        detalles.put("telefono", persona.getTelefono());
        bitacoraService.registrarEvento(
                "DOCENTES",
                "ALTA DE DOCENTE",
                "CREACION",
                saved.getId(),
                nombreCompleto,
                "Especialidad: " + (saved.getEspecialidad() != null ? saved.getEspecialidad() : "General") + " · Código: " + saved.getCodigo(),
                "realizó el registro del docente " + nombreCompleto + " (" + saved.getCodigo() + ")",
                saved.getCodigo(),
                saved.getEstado() != null ? saved.getEstado().name() : "ACTIVO",
                detalles
        );
        return toResponse(saved);
    }

    @Override @Transactional(readOnly = true)
    public List<DocenteResponse> listar() {
        return docenteRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Override @Transactional(readOnly = true)
    public DocenteResponse obtener(Long id) {
        return toResponse(find(id));
    }

    @Override @Transactional(readOnly = true)
    public String calcularSiguienteCodigo() {
        return generarCodigoDocenteUnico();
    }

    @Override @Transactional
    public DocenteResponse actualizar(Long id, DocenteRequest request) {
        Docente docente = find(id);
        Persona persona = docente.getPersona();
        persona.setNombre(request.getNombre());
        persona.setApellidoPaterno(request.getApellidoPaterno());
        persona.setApellidoMaterno(request.getApellidoMaterno());
        persona.setTelefono(request.getTelefono());
        persona.setDireccion(request.getDireccion());
        persona.setCorreo(request.getCorreo());
        if (request.getFotoUrl() != null) {
            persona.setFotoUrl(request.getFotoUrl());
        }

        // La identificación es inmutable: no se puede modificar una vez creada
        if (docente.getCodigo() == null || docente.getCodigo().isBlank()) {
            docente.setCodigo(generarCodigoDocenteUnico());
        }

        docente.setEspecialidad(request.getEspecialidad());
        personaRepository.save(persona);
        docente.setUpdatedAt(java.time.LocalDateTime.now());
        Docente saved = docenteRepository.save(docente);

        String nombreCompleto = formatNombreDocente(persona);
        Map<String, Object> detalles = new LinkedHashMap<>();
        detalles.put("codigo", saved.getCodigo());
        detalles.put("nombreCompleto", nombreCompleto);
        detalles.put("especialidad", saved.getEspecialidad());
        detalles.put("correo", persona.getCorreo());
        bitacoraService.registrarEvento(
                "DOCENTES",
                "ACTUALIZACIÓN DE DOCENTE",
                "ACTUALIZACION",
                saved.getId(),
                nombreCompleto,
                "Especialidad: " + (saved.getEspecialidad() != null ? saved.getEspecialidad() : "General") + " · Código: " + saved.getCodigo(),
                "actualizó los datos del docente " + nombreCompleto + " (" + saved.getCodigo() + ")",
                saved.getCodigo(),
                saved.getEstado() != null ? saved.getEstado().name() : "ACTIVO",
                detalles
        );
        return toResponse(saved);
    }

    @Override @Transactional
    public void desactivar(Long id) {
        Docente docente = find(id);
        docente.setEstado(EstadoRegistro.INACTIVO);
        docenteRepository.save(docente);
        String nombreCompleto = formatNombreDocente(docente.getPersona());
        bitacoraService.registrarEvento(
                "DOCENTES",
                "BAJA DE DOCENTE",
                "ELIMINACION",
                docente.getId(),
                nombreCompleto,
                "Código: " + docente.getCodigo() + " · Estado actualizado a INACTIVO",
                "dio de baja al docente " + nombreCompleto + " (" + docente.getCodigo() + ")",
                docente.getCodigo(),
                EstadoRegistro.INACTIVO.name(),
                Map.of("codigo", docente.getCodigo(), "estado", EstadoRegistro.INACTIVO.name())
        );
    }

    @Override @Transactional
    public void activar(Long id) {
        Docente docente = find(id);
        docente.setEstado(EstadoRegistro.ACTIVO);
        docenteRepository.save(docente);
        String nombreCompleto = formatNombreDocente(docente.getPersona());
        bitacoraService.registrarEvento(
                "DOCENTES",
                "REACTIVACIÓN DE DOCENTE",
                "ACTUALIZACION",
                docente.getId(),
                nombreCompleto,
                "Código: " + docente.getCodigo() + " · Estado actualizado a ACTIVO",
                "reactivó al docente " + nombreCompleto + " (" + docente.getCodigo() + ")",
                docente.getCodigo(),
                EstadoRegistro.ACTIVO.name(),
                Map.of("codigo", docente.getCodigo(), "estado", EstadoRegistro.ACTIVO.name())
        );
    }

    @Override @Transactional
    public void eliminar(Long id) {
        Docente docente = find(id);
        Persona persona = docente.getPersona();
        String nombreCompleto = formatNombreDocente(persona);
        String codigoEliminado = docente.getCodigo() != null ? docente.getCodigo() : "DOC-#" + docente.getId();

        // 1. Desvincular al docente de la tabla muchos-a-muchos grupo_docentes
        List<Grupo> gruposAsociados = grupoRepository.findByDocentesId(docente.getId());
        for (Grupo grupo : gruposAsociados) {
            if (grupo.getDocentes() != null && grupo.getDocentes().removeIf(d -> d.getId().equals(docente.getId()))) {
                grupoRepository.save(grupo);
            }
        }

        // 2. Eliminar asignaciones a grupos asociadas a este docente
        List<AsignacionDocente> asignaciones = asignacionDocenteRepository.findByDocenteOrderByFechaInicioDesc(docente);
        if (asignaciones != null && !asignaciones.isEmpty()) {
            asignacionDocenteRepository.deleteAll(asignaciones);
        }

        // 2. Eliminar cuenta de usuario asociada a su persona si existe
        if (persona != null) {
            usuarioRepository.findByPersonaId(persona.getId()).ifPresent(usuarioRepository::delete);
        }

        // 3. Eliminar físicamente al docente: esto libera de inmediato su código (ej. DOC-002)
        // para que pueda ser reasignado a un nuevo docente
        docenteRepository.delete(docente);

        // 4. Eliminar la persona correspondiente
        if (persona != null) {
            personaRepository.delete(persona);
        }

        bitacoraService.registrarEvento(
                "DOCENTES",
                "ELIMINACIÓN DE DOCENTE",
                "ELIMINACION",
                id,
                nombreCompleto,
                "Código liberado: " + codigoEliminado,
                "eliminó permanentemente al docente " + nombreCompleto + " (" + codigoEliminado + ")",
                codigoEliminado,
                "ELIMINADO",
                Map.of("codigo", codigoEliminado, "nombreCompleto", nombreCompleto)
        );
    }

    private String formatNombreDocente(Persona p) {
        if (p == null) return "Docente";
        return String.format("%s %s %s",
                p.getNombre() != null ? p.getNombre() : "",
                p.getApellidoPaterno() != null ? p.getApellidoPaterno() : "",
                p.getApellidoMaterno() != null ? p.getApellidoMaterno() : "").trim().replaceAll("\\s+", " ");
    }

    /**
     * Busca secuencialmente desde 1 hacia arriba el PRIMER código libre (DOC-001, DOC-002, etc.).
     * Si un docente intermedio fue eliminado, su identificador queda libre y se reutiliza de inmediato.
     */
    private String generarCodigoDocenteUnico() {
        int num = 1;
        while (true) {
            String candidate = String.format("DOC-%03d", num);
            if (!docenteRepository.existsByCodigoIgnoreCase(candidate)) {
                return candidate;
            }
            num++;
        }
    }

    private Docente find(Long id) {
        return docenteRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Docente no encontrado."));
    }

    private DocenteResponse toResponse(Docente x) {
        Persona p = x.getPersona();
        String codigo = x.getCodigo() != null && !x.getCodigo().isBlank() ? x.getCodigo() : String.format("DOC-%03d", x.getId());
        return DocenteResponse.builder().id(x.getId()).personaId(p != null ? p.getId() : null)
                .codigo(codigo)
                .nombre(p != null ? p.getNombre() : "")
                .apellidoPaterno(p != null ? p.getApellidoPaterno() : "").apellidoMaterno(p != null ? p.getApellidoMaterno() : "")
                .telefono(p != null ? p.getTelefono() : "").direccion(p != null ? p.getDireccion() : "").correo(p != null ? p.getCorreo() : "")
                .fotoUrl(p != null ? p.getFotoUrl() : null)
                .especialidad(x.getEspecialidad()).estado(x.getEstado()).build();
    }
}
