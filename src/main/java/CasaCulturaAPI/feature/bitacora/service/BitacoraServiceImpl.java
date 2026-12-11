package CasaCulturaAPI.feature.bitacora.service;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.bitacora.dto.BitacoraEventoDto;
import CasaCulturaAPI.feature.bitacora.dto.BitacoraEventoDto.EspecificacionItem;
import CasaCulturaAPI.feature.bitacora.entity.BitacoraActividad;
import CasaCulturaAPI.feature.bitacora.repository.BitacoraActividadRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.HorarioRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.feature.pagos.repository.PagoRepository;
import CasaCulturaAPI.shared.entity.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class BitacoraServiceImpl implements BitacoraService {

    private final BitacoraActividadRepository bitacoraRepository;
    private final UsuarioRepository usuarioRepository;
    private final AlumnoRepository alumnoRepository;
    private final DocenteRepository docenteRepository;
    private final GrupoRepository grupoRepository;
    private final HorarioRepository horarioRepository;
    private final InscripcionRepository inscripcionRepository;
    private final PagoRepository pagoRepository;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private record ActorInfo(String username, String nombre, String rol, boolean esSistema) {}

    @Override
    @Transactional
    public void registrarEvento(
            String modulo,
            String accion,
            String tipoOperacion,
            Long entidadId,
            String titulo,
            String subtitulo,
            String resumenAccion,
            String identificador,
            String estado,
            Map<String, Object> detalles
    ) {
        try {
            ActorInfo actor = resolverActorActual();
            String actorPrefix = actor.username() != null ? actor.username() : SISTEMA_FALLBACK_NOMBRE;
            String resumenFinal = (resumenAccion != null && !resumenAccion.isBlank())
                    ? actorPrefix + " " + resumenAccion.trim()
                    : actorPrefix + " ejecutó " + accion.toLowerCase(Locale.ROOT) + " sobre " + titulo;

            Map<String, Object> safeDetalles = new LinkedHashMap<>();
            if (detalles != null) {
                safeDetalles.putAll(detalles);
            }
            safeDetalles.put("realizadoPorUsuario", actor.username() != null ? actor.username() : SISTEMA_FALLBACK_NOMBRE);
            safeDetalles.put("realizadoPorNombre", actor.nombre());
            safeDetalles.put("realizadoPorRol", formatRoleLabel(actor.rol()));

            String json = serializeMap(safeDetalles);

            BitacoraActividad evento = BitacoraActividad.builder()
                    .modulo(normalizeModulo(modulo))
                    .accion(truncate(accion, 100))
                    .tipoOperacion(truncate(tipoOperacion != null ? tipoOperacion : "ACTUALIZACION", 30))
                    .entidadId(entidadId)
                    .titulo(truncate(titulo != null ? titulo : "Registro", 255))
                    .subtitulo(truncate(subtitulo, 500))
                    .resumen(truncate(resumenFinal, 500))
                    .identificador(truncate(identificador, 100))
                    .estado(truncate(estado, 50))
                    .usuarioUsername(actor.username())
                    .usuarioNombre(truncate(actor.nombre(), 200))
                    .usuarioRol(truncate(actor.rol(), 60))
                    .detallesJson(json)
                    .build();

            bitacoraRepository.save(evento);
        } catch (Exception ex) {
            log.warn("No se pudo registrar el evento de bitácora [{}/{}]: {}", modulo, accion, ex.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<BitacoraEventoDto> listarEventos(String modulo, String accion, String query) {
        Map<String, Usuario> usuariosPorUsername = new HashMap<>();
        List<Usuario> todosUsuarios = usuarioRepository.findAll();
        for (Usuario u : todosUsuarios) {
            if (u.getNombreUsuario() != null) {
                usuariosPorUsername.put(u.getNombreUsuario().toLowerCase(Locale.ROOT), u);
            }
        }

        List<BitacoraEventoDto> resultado = new ArrayList<>();
        Set<String> creacionesRegistradas = new HashSet<>();

        // 1. Eventos explícitos persistidos en bitacora_actividad
        List<BitacoraActividad> registrados = bitacoraRepository.findAllByOrderByCreatedAtDescIdDesc();
        for (BitacoraActividad ev : registrados) {
            if (ev.getEntidadId() != null && "CREACION".equalsIgnoreCase(ev.getTipoOperacion())) {
                creacionesRegistradas.add(ev.getModulo() + ":" + ev.getEntidadId());
            }
            resultado.add(mapActividadToDto(ev, usuariosPorUsername));
        }

        // 2. Registros históricos o directos en tablas de dominio sin evento CREACION en bitacora_actividad
        agregarHistoricoAlumnos(resultado, creacionesRegistradas, usuariosPorUsername);
        agregarHistoricoDocentes(resultado, creacionesRegistradas, usuariosPorUsername);
        agregarHistoricoGrupos(resultado, creacionesRegistradas, usuariosPorUsername);
        agregarHistoricoHorarios(resultado, creacionesRegistradas, usuariosPorUsername);
        agregarHistoricoInscripciones(resultado, creacionesRegistradas, usuariosPorUsername);
        agregarHistoricoPagos(resultado, creacionesRegistradas, usuariosPorUsername);
        agregarHistoricoUsuarios(resultado, creacionesRegistradas, todosUsuarios, usuariosPorUsername);

        // 3. Filtrado opcional
        String moduloNorm = (modulo != null && !modulo.isBlank() && !"TODOS".equalsIgnoreCase(modulo))
                ? modulo.trim().toUpperCase(Locale.ROOT)
                : null;
        String accionNorm = (accion != null && !accion.isBlank() && !"ALL".equalsIgnoreCase(accion))
                ? accion.trim().toUpperCase(Locale.ROOT)
                : null;
        String qNorm = (query != null && !query.isBlank()) ? query.trim().toLowerCase(Locale.ROOT) : null;

        return resultado.stream()
                .filter(e -> moduloNorm == null || moduloNorm.equalsIgnoreCase(e.getModulo()))
                .filter(e -> accionNorm == null
                        || containsIgnoreCase(e.getAccion(), accionNorm)
                        || accionNorm.equalsIgnoreCase(e.getTipoOperacion()))
                .filter(e -> matchesQuery(e, qNorm))
                .sorted(Comparator
                        .comparing(BitacoraEventoDto::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(BitacoraEventoDto::getRawId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private BitacoraEventoDto mapActividadToDto(BitacoraActividad ev, Map<String, Usuario> usuariosPorUsername) {
        String username = firstNonBlank(ev.getUsuarioUsername(), ev.getModificadoPor(), ev.getCreadoPor());
        ActorInfo actor = username != null
                ? resolverActorPorUsername(username, ev.getUsuarioNombre(), ev.getUsuarioRol(), usuariosPorUsername)
                : new ActorInfo(null, SISTEMA_FALLBACK_NOMBRE, SISTEMA_ROL, true);

        Map<String, Object> detalles = deserializeMap(ev.getDetallesJson());
        List<EspecificacionItem> specs = new ArrayList<>();
        specs.add(spec("Realizado por", formatActorDisplay(actor)));
        specs.add(spec("Rol del Responsable", formatRoleLabel(actor.rol())));
        specs.add(spec("Acción Registrada", ev.getAccion()));
        if (ev.getIdentificador() != null && !ev.getIdentificador().isBlank()) {
            specs.add(spec("Identificador", ev.getIdentificador()));
        }
        if (ev.getEstado() != null && !ev.getEstado().isBlank()) {
            specs.add(spec("Estado", ev.getEstado()));
        }
        for (Map.Entry<String, Object> entry : detalles.entrySet()) {
            if (entry.getValue() == null) continue;
            if (entry.getKey().startsWith("realizadoPor")) continue;
            specs.add(spec(humanizeKey(entry.getKey()), String.valueOf(entry.getValue())));
        }

        return BitacoraEventoDto.builder()
                .id("EVT-" + ev.getId())
                .rawId(ev.getEntidadId() != null ? ev.getEntidadId() : ev.getId())
                .modulo(ev.getModulo())
                .moduloLabel(formatModuloLabel(ev.getModulo()))
                .accion(ev.getAccion())
                .tipoOperacion(ev.getTipoOperacion())
                .titulo(ev.getTitulo())
                .subtitulo(ev.getSubtitulo())
                .resumen(ev.getResumen())
                .identificador(ev.getIdentificador() != null ? ev.getIdentificador() : "EVT-#" + ev.getId())
                .estado(ev.getEstado() != null ? ev.getEstado() : "CONFIRMADO")
                .createdAt(ev.getCreatedAt())
                .updatedAt(ev.getUpdatedAt())
                .usuarioUsername(actor.username())
                .usuarioNombre(actor.nombre())
                .usuarioRol(actor.rol())
                .usuarioRolLabel(formatRoleLabel(actor.rol()))
                .esSistema(actor.esSistema())
                .creadoPor(ev.getCreadoPor())
                .modificadoPor(ev.getModificadoPor())
                .especificaciones(specs)
                .detalles(detalles)
                .build();
    }

    private void agregarHistoricoAlumnos(
            List<BitacoraEventoDto> target,
            Set<String> creacionesRegistradas,
            Map<String, Usuario> usuariosPorUsername
    ) {
        for (Alumno a : alumnoRepository.findAll()) {
            if (creacionesRegistradas.contains("ALUMNOS:" + a.getId())) continue;
            Persona p = a.getPersona();
            String nombreCompleto = formatPersonaNombre(p, "Alumno #" + a.getId());
            String actorUser = firstNonBlank(a.getModificadoPor(), a.getCreadoPor());
            ActorInfo actor = resolverActorHistorico(actorUser, usuariosPorUsername);
            String identificador = a.getMatricula() != null ? a.getMatricula() : "#" + a.getId();
            String estado = a.getEstado() != null ? a.getEstado().name() : "ACTIVO";

            Map<String, Object> detalles = new LinkedHashMap<>();
            detalles.put("id", a.getId());
            detalles.put("matricula", identificador);
            detalles.put("nombreCompleto", nombreCompleto);
            detalles.put("curp", p != null && p.getCurp() != null ? p.getCurp() : "No registrada");
            detalles.put("correo", p != null && p.getCorreo() != null ? p.getCorreo() : "Sin correo");
            detalles.put("telefono", p != null && p.getTelefono() != null ? p.getTelefono() : "Sin teléfono");
            detalles.put("estado", estado);
            detalles.put("creadoPor", a.getCreadoPor() != null ? a.getCreadoPor() : SISTEMA_FALLBACK_NOMBRE);
            detalles.put("modificadoPor", a.getModificadoPor() != null ? a.getModificadoPor() : SISTEMA_FALLBACK_NOMBRE);

            List<EspecificacionItem> specs = List.of(
                    spec("ID en Base de Datos", String.valueOf(a.getId())),
                    spec("Matrícula Oficial", identificador),
                    spec("Nombre Completo", nombreCompleto),
                    spec("CURP", p != null && p.getCurp() != null ? p.getCurp() : "No registrada"),
                    spec("Correo Electrónico", p != null && p.getCorreo() != null ? p.getCorreo() : "Sin correo"),
                    spec("Teléfono", p != null && p.getTelefono() != null ? p.getTelefono() : "Sin teléfono"),
                    spec("Fotografía Oficial", p != null && p.getFotoUrl() != null ? "Registrada" : "Sin fotografía"),
                    spec("Estado", estado)
            );

            target.add(BitacoraEventoDto.builder()
                    .id("ALU-" + a.getId())
                    .rawId(a.getId())
                    .modulo("ALUMNOS")
                    .moduloLabel("Alumnos")
                    .accion("ALTA DE ALUMNO")
                    .tipoOperacion("CREACION")
                    .titulo(nombreCompleto)
                    .subtitulo("Matrícula: " + identificador + " · Expediente escolar registrado")
                    .resumen(buildResumenHistorico(actor, "realizó el registro del alumno " + nombreCompleto + " (" + identificador + ")"))
                    .identificador(identificador)
                    .estado(estado)
                    .createdAt(a.getCreatedAt())
                    .updatedAt(a.getUpdatedAt())
                    .usuarioUsername(actor.username())
                    .usuarioNombre(actor.nombre())
                    .usuarioRol(actor.rol())
                    .usuarioRolLabel(formatRoleLabel(actor.rol()))
                    .esSistema(actor.esSistema())
                    .creadoPor(a.getCreadoPor())
                    .modificadoPor(a.getModificadoPor())
                    .especificaciones(specs)
                    .detalles(detalles)
                    .build());
        }
    }

    private void agregarHistoricoDocentes(
            List<BitacoraEventoDto> target,
            Set<String> creacionesRegistradas,
            Map<String, Usuario> usuariosPorUsername
    ) {
        for (Docente d : docenteRepository.findAll()) {
            if (creacionesRegistradas.contains("DOCENTES:" + d.getId())) continue;
            Persona p = d.getPersona();
            String nombreCompleto = formatPersonaNombre(p, "Docente #" + d.getId());
            String actorUser = firstNonBlank(d.getModificadoPor(), d.getCreadoPor());
            ActorInfo actor = resolverActorHistorico(actorUser, usuariosPorUsername);
            String identificador = d.getCodigo() != null ? d.getCodigo() : "DOC-#" + d.getId();
            String estado = d.getEstado() != null ? d.getEstado().name() : "ACTIVO";

            Map<String, Object> detalles = new LinkedHashMap<>();
            detalles.put("id", d.getId());
            detalles.put("codigo", identificador);
            detalles.put("nombreCompleto", nombreCompleto);
            detalles.put("especialidad", d.getEspecialidad() != null ? d.getEspecialidad() : "General");
            detalles.put("correo", p != null && p.getCorreo() != null ? p.getCorreo() : "No registrado");
            detalles.put("estado", estado);

            List<EspecificacionItem> specs = List.of(
                    spec("ID en Base de Datos", String.valueOf(d.getId())),
                    spec("Código de Docente", identificador),
                    spec("Nombre del Maestro", nombreCompleto),
                    spec("Especialidad Artística", d.getEspecialidad() != null ? d.getEspecialidad() : "General"),
                    spec("Correo Electrónico", p != null && p.getCorreo() != null ? p.getCorreo() : "No registrado"),
                    spec("Teléfono", p != null && p.getTelefono() != null ? p.getTelefono() : "No registrado"),
                    spec("Estado", estado)
            );

            target.add(BitacoraEventoDto.builder()
                    .id("DOC-" + d.getId())
                    .rawId(d.getId())
                    .modulo("DOCENTES")
                    .moduloLabel("Docentes")
                    .accion("ALTA DE DOCENTE")
                    .tipoOperacion("CREACION")
                    .titulo(nombreCompleto)
                    .subtitulo("Especialidad: " + (d.getEspecialidad() != null ? d.getEspecialidad() : "General") + " · Código: " + identificador)
                    .resumen(buildResumenHistorico(actor, "realizó el registro del docente " + nombreCompleto + " (" + identificador + ")"))
                    .identificador(identificador)
                    .estado(estado)
                    .createdAt(d.getCreatedAt())
                    .updatedAt(d.getUpdatedAt())
                    .usuarioUsername(actor.username())
                    .usuarioNombre(actor.nombre())
                    .usuarioRol(actor.rol())
                    .usuarioRolLabel(formatRoleLabel(actor.rol()))
                    .esSistema(actor.esSistema())
                    .creadoPor(d.getCreadoPor())
                    .modificadoPor(d.getModificadoPor())
                    .especificaciones(specs)
                    .detalles(detalles)
                    .build());
        }
    }

    private void agregarHistoricoGrupos(
            List<BitacoraEventoDto> target,
            Set<String> creacionesRegistradas,
            Map<String, Usuario> usuariosPorUsername
    ) {
        for (Grupo g : grupoRepository.findAll()) {
            if (creacionesRegistradas.contains("GRUPOS:" + g.getId())) continue;
            String cursoNombre = (g.getOferta() != null && g.getOferta().getCurso() != null)
                    ? g.getOferta().getCurso().getNombre()
                    : "Taller Cultural";
            String actorUser = firstNonBlank(g.getModificadoPor(), g.getCreadoPor());
            ActorInfo actor = resolverActorHistorico(actorUser, usuariosPorUsername);
            String estado = g.getEstado() != null ? g.getEstado().name() : "ACTIVO";

            Map<String, Object> detalles = new LinkedHashMap<>();
            detalles.put("id", g.getId());
            detalles.put("nombreGrupo", g.getNombreGrupo());
            detalles.put("taller", cursoNombre);
            detalles.put("estado", estado);

            List<EspecificacionItem> specs = List.of(
                    spec("ID del Grupo", String.valueOf(g.getId())),
                    spec("Nombre del Grupo", g.getNombreGrupo()),
                    spec("Taller / Curso Asociado", cursoNombre),
                    spec("Categoría de Edad", g.getCategoria() != null ? g.getCategoria().getNombre() : "General"),
                    spec("Estado", estado)
            );

            target.add(BitacoraEventoDto.builder()
                    .id("GRP-" + g.getId())
                    .rawId(g.getId())
                    .modulo("GRUPOS")
                    .moduloLabel("Grupos y Talleres")
                    .accion("CONFIGURACIÓN DE GRUPO")
                    .tipoOperacion("CREACION")
                    .titulo(g.getNombreGrupo())
                    .subtitulo("Taller: " + cursoNombre)
                    .resumen(buildResumenHistorico(actor, "configuró el grupo " + g.getNombreGrupo() + " (" + cursoNombre + ")"))
                    .identificador("GRP-#" + g.getId())
                    .estado(estado)
                    .createdAt(g.getCreatedAt())
                    .updatedAt(g.getUpdatedAt())
                    .usuarioUsername(actor.username())
                    .usuarioNombre(actor.nombre())
                    .usuarioRol(actor.rol())
                    .usuarioRolLabel(formatRoleLabel(actor.rol()))
                    .esSistema(actor.esSistema())
                    .creadoPor(g.getCreadoPor())
                    .modificadoPor(g.getModificadoPor())
                    .especificaciones(specs)
                    .detalles(detalles)
                    .build());
        }
    }

    private void agregarHistoricoHorarios(
            List<BitacoraEventoDto> target,
            Set<String> creacionesRegistradas,
            Map<String, Usuario> usuariosPorUsername
    ) {
        for (Horario h : horarioRepository.findAll()) {
            if (creacionesRegistradas.contains("HORARIOS:" + h.getId())) continue;
            String grupoNombre = h.getGrupo() != null ? h.getGrupo().getNombreGrupo() : "Grupo";
            String diaEs = formatDayOfWeek(h.getDia());
            String rango = (h.getHoraInicio() != null ? h.getHoraInicio().toString() : "")
                    + " - " + (h.getHoraFin() != null ? h.getHoraFin().toString() : "");
            String actorUser = firstNonBlank(h.getModificadoPor(), h.getCreadoPor());
            ActorInfo actor = resolverActorHistorico(actorUser, usuariosPorUsername);

            Map<String, Object> detalles = new LinkedHashMap<>();
            detalles.put("id", h.getId());
            detalles.put("dia", diaEs);
            detalles.put("horario", rango);
            detalles.put("grupo", grupoNombre);

            List<EspecificacionItem> specs = List.of(
                    spec("ID Horario", String.valueOf(h.getId())),
                    spec("Día de la Semana", diaEs),
                    spec("Horario", rango),
                    spec("Grupo Vinculado", grupoNombre)
            );

            target.add(BitacoraEventoDto.builder()
                    .id("HOR-" + h.getId())
                    .rawId(h.getId())
                    .modulo("HORARIOS")
                    .moduloLabel("Horarios")
                    .accion("ASIGNACIÓN DE HORARIO")
                    .tipoOperacion("CREACION")
                    .titulo(diaEs + " · " + rango)
                    .subtitulo("Grupo: " + grupoNombre)
                    .resumen(buildResumenHistorico(actor, "asignó el horario " + diaEs + " (" + rango + ") al grupo " + grupoNombre))
                    .identificador("HOR-#" + h.getId())
                    .estado("VIGENTE")
                    .createdAt(h.getCreatedAt())
                    .updatedAt(h.getUpdatedAt())
                    .usuarioUsername(actor.username())
                    .usuarioNombre(actor.nombre())
                    .usuarioRol(actor.rol())
                    .usuarioRolLabel(formatRoleLabel(actor.rol()))
                    .esSistema(actor.esSistema())
                    .creadoPor(h.getCreadoPor())
                    .modificadoPor(h.getModificadoPor())
                    .especificaciones(specs)
                    .detalles(detalles)
                    .build());
        }
    }

    private void agregarHistoricoInscripciones(
            List<BitacoraEventoDto> target,
            Set<String> creacionesRegistradas,
            Map<String, Usuario> usuariosPorUsername
    ) {
        for (Inscripcion i : inscripcionRepository.findAll()) {
            if (creacionesRegistradas.contains("INSCRIPCIONES:" + i.getId())) continue;
            String alumnoNombre = i.getAlumno() != null
                    ? formatPersonaNombre(i.getAlumno().getPersona(), "Alumno")
                    : "Alumno";
            String matricula = i.getAlumno() != null && i.getAlumno().getMatricula() != null
                    ? i.getAlumno().getMatricula()
                    : "N/A";
            String grupoNombre = i.getGrupo() != null ? i.getGrupo().getNombreGrupo() : "Grupo";
            String actorUser = firstNonBlank(i.getModificadoPor(), i.getCreadoPor());
            ActorInfo actor = resolverActorHistorico(actorUser, usuariosPorUsername);
            String estado = i.getEstado() != null ? i.getEstado().name() : "ACTIVA";

            Map<String, Object> detalles = new LinkedHashMap<>();
            detalles.put("id", i.getId());
            detalles.put("alumno", alumnoNombre);
            detalles.put("matricula", matricula);
            detalles.put("grupo", grupoNombre);
            detalles.put("fechaInscripcion", i.getFechaInscripcion() != null ? i.getFechaInscripcion().toString() : "Reciente");
            detalles.put("estado", estado);

            List<EspecificacionItem> specs = List.of(
                    spec("ID Inscripción", String.valueOf(i.getId())),
                    spec("Alumno Inscrito", alumnoNombre),
                    spec("Matrícula", matricula),
                    spec("Taller / Grupo", grupoNombre),
                    spec("Fecha de Inscripción", i.getFechaInscripcion() != null ? i.getFechaInscripcion().toString() : "No registrada"),
                    spec("Estado", estado)
            );

            target.add(BitacoraEventoDto.builder()
                    .id("INS-" + i.getId())
                    .rawId(i.getId())
                    .modulo("INSCRIPCIONES")
                    .moduloLabel("Inscripciones")
                    .accion("REGISTRO DE INSCRIPCIÓN")
                    .tipoOperacion("CREACION")
                    .titulo(alumnoNombre + " en " + grupoNombre)
                    .subtitulo("Matrícula: " + matricula + " · Fecha: " + (i.getFechaInscripcion() != null ? i.getFechaInscripcion() : "Reciente"))
                    .resumen(buildResumenHistorico(actor, "registró la inscripción de " + alumnoNombre + " en " + grupoNombre))
                    .identificador("FOLIO-" + i.getId())
                    .estado(estado)
                    .createdAt(i.getCreatedAt())
                    .updatedAt(i.getUpdatedAt())
                    .usuarioUsername(actor.username())
                    .usuarioNombre(actor.nombre())
                    .usuarioRol(actor.rol())
                    .usuarioRolLabel(formatRoleLabel(actor.rol()))
                    .esSistema(actor.esSistema())
                    .creadoPor(i.getCreadoPor())
                    .modificadoPor(i.getModificadoPor())
                    .especificaciones(specs)
                    .detalles(detalles)
                    .build());
        }
    }

    private void agregarHistoricoPagos(
            List<BitacoraEventoDto> target,
            Set<String> creacionesRegistradas,
            Map<String, Usuario> usuariosPorUsername
    ) {
        for (Pago p : pagoRepository.findAll()) {
            if (creacionesRegistradas.contains("PAGOS:" + p.getId())) continue;
            String alumnoNombre = (p.getInscripcion() != null && p.getInscripcion().getAlumno() != null)
                    ? formatPersonaNombre(p.getInscripcion().getAlumno().getPersona(), "Alumno")
                    : "Alumno";
            String tipoPago = p.getTipoPago() != null ? p.getTipoPago().name() : "PAGO";
            String estado = p.getEstado() != null ? p.getEstado().name() : "PENDIENTE";
            double monto = p.getMonto() != null ? p.getMonto() : 0.0;
            String folio = p.getReferencia() != null && !p.getReferencia().isBlank()
                    ? p.getReferencia()
                    : "RECIBO-#" + p.getId();
            String actorUser = firstNonBlank(p.getModificadoPor(), p.getCreadoPor());
            ActorInfo actor = resolverActorHistorico(actorUser, usuariosPorUsername);

            Map<String, Object> detalles = new LinkedHashMap<>();
            detalles.put("id", p.getId());
            detalles.put("folio", folio);
            detalles.put("alumno", alumnoNombre);
            detalles.put("tipoPago", tipoPago);
            detalles.put("monto", String.format(Locale.US, "$%.2f MXN", monto));
            detalles.put("periodo", p.getPeriodo() != null ? p.getPeriodo() : "General");
            detalles.put("estado", estado);

            List<EspecificacionItem> specs = List.of(
                    spec("ID Recibo de Pago", String.valueOf(p.getId())),
                    spec("Folio / Referencia", folio),
                    spec("Alumno", alumnoNombre),
                    spec("Concepto / Tipo de Pago", tipoPago),
                    spec("Monto Total", String.format(Locale.US, "$%.2f MXN", monto)),
                    spec("Periodo de Cobertura", p.getPeriodo() != null ? p.getPeriodo() : "General"),
                    spec("Fecha de Pago", p.getFechaPago() != null ? p.getFechaPago().toString() : "Pendiente"),
                    spec("Estado del Pago", estado)
            );

            String accion = "PAGADO".equals(estado) ? "PAGO LIQUIDADO" : "COBRO REGISTRADO";
            target.add(BitacoraEventoDto.builder()
                    .id("PAG-" + p.getId())
                    .rawId(p.getId())
                    .modulo("PAGOS")
                    .moduloLabel("Pagos y Cobros")
                    .accion(accion)
                    .tipoOperacion("PAGO")
                    .titulo(tipoPago + " · " + String.format(Locale.US, "$%.2f MXN", monto))
                    .subtitulo("Alumno: " + alumnoNombre + " · Periodo: " + (p.getPeriodo() != null ? p.getPeriodo() : "General"))
                    .resumen(buildResumenHistorico(actor,
                            ("PAGADO".equals(estado) ? "registró el pago liquidado" : "registró el cobro")
                                    + " (" + tipoPago + " " + String.format(Locale.US, "$%.2f MXN", monto) + ") de " + alumnoNombre))
                    .identificador(folio)
                    .estado(estado)
                    .createdAt(p.getCreatedAt())
                    .updatedAt(p.getUpdatedAt())
                    .usuarioUsername(actor.username())
                    .usuarioNombre(actor.nombre())
                    .usuarioRol(actor.rol())
                    .usuarioRolLabel(formatRoleLabel(actor.rol()))
                    .esSistema(actor.esSistema())
                    .creadoPor(p.getCreadoPor())
                    .modificadoPor(p.getModificadoPor())
                    .especificaciones(specs)
                    .detalles(detalles)
                    .build());
        }
    }

    private void agregarHistoricoUsuarios(
            List<BitacoraEventoDto> target,
            Set<String> creacionesRegistradas,
            List<Usuario> usuarios,
            Map<String, Usuario> usuariosPorUsername
    ) {
        for (Usuario u : usuarios) {
            if (creacionesRegistradas.contains("SEGURIDAD:" + u.getId())) continue;
            String rolNombre = u.getRol() != null && u.getRol().getNombre() != null
                    ? normalizeRole(u.getRol().getNombre())
                    : "USUARIO";
            String actorUser = firstNonBlank(u.getModificadoPor(), u.getCreadoPor());
            ActorInfo actor = resolverActorHistorico(actorUser, usuariosPorUsername);
            String estado = u.getEstado() != null ? u.getEstado().name() : "ACTIVO";

            Map<String, Object> detalles = new LinkedHashMap<>();
            detalles.put("id", u.getId());
            detalles.put("nombreUsuario", u.getNombreUsuario());
            detalles.put("rol", rolNombre);
            detalles.put("estado", estado);
            detalles.put("debeCambiarPassword", Boolean.TRUE.equals(u.getDebeCambiarPassword()));

            List<EspecificacionItem> specs = List.of(
                    spec("ID de Usuario", String.valueOf(u.getId())),
                    spec("Nombre de Usuario", u.getNombreUsuario()),
                    spec("Rol Asignado (RBAC)", formatRoleLabel(rolNombre)),
                    spec("Estado de la Cuenta", estado),
                    spec("Debe Cambiar Contraseña", Boolean.TRUE.equals(u.getDebeCambiarPassword()) ? "SÍ (Obligatorio en primer acceso)" : "NO (Actualizada)"),
                    spec("Cifrado de Clave", "BCrypt Salted Hash (Resguardado)")
            );

            target.add(BitacoraEventoDto.builder()
                    .id("USR-" + u.getId())
                    .rawId(u.getId())
                    .modulo("SEGURIDAD")
                    .moduloLabel("Usuarios y Seguridad")
                    .accion(Boolean.TRUE.equals(u.getDebeCambiarPassword()) ? "CLAVE PENDIENTE DE CAMBIO" : "USUARIO ACTIVO")
                    .tipoOperacion("SEGURIDAD")
                    .titulo("Usuario: @" + u.getNombreUsuario())
                    .subtitulo("Rol: " + formatRoleLabel(rolNombre) + " · Acceso seguro al sistema")
                    .resumen(buildResumenHistorico(actor, "registró la cuenta de usuario @" + u.getNombreUsuario() + " (" + formatRoleLabel(rolNombre) + ")"))
                    .identificador("USR-#" + u.getId())
                    .estado(estado)
                    .createdAt(u.getCreatedAt())
                    .updatedAt(u.getUpdatedAt())
                    .usuarioUsername(actor.username())
                    .usuarioNombre(actor.nombre())
                    .usuarioRol(actor.rol())
                    .usuarioRolLabel(formatRoleLabel(actor.rol()))
                    .esSistema(actor.esSistema())
                    .creadoPor(u.getCreadoPor())
                    .modificadoPor(u.getModificadoPor())
                    .especificaciones(specs)
                    .detalles(detalles)
                    .build());
        }
    }

    private ActorInfo resolverActorActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return new ActorInfo(null, SISTEMA_FALLBACK_NOMBRE, SISTEMA_ROL, true);
        }
        String username = auth.getName();
        if (username == null || username.isBlank() || "anonymousUser".equalsIgnoreCase(username)) {
            return new ActorInfo(null, SISTEMA_FALLBACK_NOMBRE, SISTEMA_ROL, true);
        }

        Optional<Usuario> usuarioOpt = usuarioRepository.findByNombreUsuario(username.trim());
        if (usuarioOpt.isPresent()) {
            Usuario u = usuarioOpt.get();
            String fullName = formatPersonaNombre(u.getPersona(), u.getNombreUsuario());
            String rol = u.getRol() != null && u.getRol().getNombre() != null
                    ? normalizeRole(u.getRol().getNombre())
                    : extractRoleFromAuth(auth);
            return new ActorInfo(u.getNombreUsuario(), fullName, rol, false);
        }

        String rolAuth = extractRoleFromAuth(auth);
        return new ActorInfo(username.trim(), username.trim(), rolAuth, false);
    }

    private ActorInfo resolverActorHistorico(String username, Map<String, Usuario> usuariosPorUsername) {
        if (username == null || username.isBlank()) {
            return new ActorInfo(null, SISTEMA_FALLBACK_NOMBRE, SISTEMA_ROL, true);
        }
        return resolverActorPorUsername(username, null, null, usuariosPorUsername);
    }

    private ActorInfo resolverActorPorUsername(
            String username,
            String fallbackNombre,
            String fallbackRol,
            Map<String, Usuario> usuariosPorUsername
    ) {
        Usuario u = usuariosPorUsername.get(username.trim().toLowerCase(Locale.ROOT));
        if (u != null) {
            String fullName = formatPersonaNombre(u.getPersona(), u.getNombreUsuario());
            String rol = u.getRol() != null && u.getRol().getNombre() != null
                    ? normalizeRole(u.getRol().getNombre())
                    : (fallbackRol != null ? normalizeRole(fallbackRol) : "USUARIO");
            return new ActorInfo(u.getNombreUsuario(), fullName, rol, false);
        }
        String nombre = (fallbackNombre != null && !fallbackNombre.isBlank()) ? fallbackNombre : username.trim();
        String rol = (fallbackRol != null && !fallbackRol.isBlank()) ? normalizeRole(fallbackRol) : "USUARIO";
        return new ActorInfo(username.trim(), nombre, rol, false);
    }

    private String buildResumenHistorico(ActorInfo actor, String accionFrase) {
        if (actor.esSistema()) {
            return SISTEMA_FALLBACK_NOMBRE + " · " + capitalizeFirst(accionFrase);
        }
        return actor.username() + " " + accionFrase;
    }

    private boolean matchesQuery(BitacoraEventoDto e, String qNorm) {
        if (qNorm == null) return true;
        return containsLower(e.getTitulo(), qNorm)
                || containsLower(e.getSubtitulo(), qNorm)
                || containsLower(e.getResumen(), qNorm)
                || containsLower(e.getIdentificador(), qNorm)
                || containsLower(e.getModuloLabel(), qNorm)
                || containsLower(e.getAccion(), qNorm)
                || containsLower(e.getEstado(), qNorm)
                || containsLower(e.getUsuarioUsername(), qNorm)
                || containsLower(e.getUsuarioNombre(), qNorm)
                || containsLower(e.getUsuarioRol(), qNorm)
                || containsLower(e.getUsuarioRolLabel(), qNorm)
                || containsLower(e.getCreadoPor(), qNorm)
                || containsLower(e.getModificadoPor(), qNorm);
    }

    private static boolean containsLower(String value, String needleLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needleLower);
    }

    private static boolean containsIgnoreCase(String value, String needleUpper) {
        return value != null && value.toUpperCase(Locale.ROOT).contains(needleUpper);
    }

    private static String extractRoleFromAuth(Authentication auth) {
        if (auth == null || auth.getAuthorities() == null) return "USUARIO";
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(Objects::nonNull)
                .map(BitacoraServiceImpl::normalizeRole)
                .findFirst()
                .orElse("USUARIO");
    }

    private static String normalizeRole(String role) {
        if (role == null || role.isBlank()) return SISTEMA_ROL;
        String clean = role.trim().toUpperCase(Locale.ROOT);
        return clean.startsWith("ROLE_") ? clean.substring(5) : clean;
    }

    private static String formatRoleLabel(String role) {
        return switch (normalizeRole(role)) {
            case "SUPER_ADMIN" -> "Super Admin";
            case "ADMIN" -> "Administrador";
            case "SUPERVISOR" -> "Supervisor";
            case "DOCENTE" -> "Docente";
            case "ALUMNO" -> "Alumno";
            case "SISTEMA" -> "Sistema";
            default -> role != null && !role.isBlank() ? role : "Sistema";
        };
    }

    private static String formatModuloLabel(String modulo) {
        if (modulo == null) return "General";
        return switch (modulo.toUpperCase(Locale.ROOT)) {
            case "ALUMNOS" -> "Alumnos";
            case "DOCENTES" -> "Docentes";
            case "GRUPOS" -> "Grupos y Talleres";
            case "HORARIOS" -> "Horarios";
            case "INSCRIPCIONES" -> "Inscripciones";
            case "PAGOS" -> "Pagos y Cobros";
            case "SEGURIDAD" -> "Usuarios y Seguridad";
            default -> modulo;
        };
    }

    private static String formatActorDisplay(ActorInfo actor) {
        if (actor.esSistema()) return SISTEMA_FALLBACK_NOMBRE;
        if (actor.nombre() != null && !actor.nombre().equalsIgnoreCase(actor.username())) {
            return actor.nombre() + " (@" + actor.username() + ")";
        }
        return "@" + actor.username();
    }

    private static String formatPersonaNombre(Persona p, String fallback) {
        if (p == null) return fallback;
        StringBuilder sb = new StringBuilder();
        if (p.getNombre() != null && !p.getNombre().isBlank()) sb.append(p.getNombre().trim());
        if (p.getApellidoPaterno() != null && !p.getApellidoPaterno().isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(p.getApellidoPaterno().trim());
        }
        if (p.getApellidoMaterno() != null && !p.getApellidoMaterno().isBlank()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(p.getApellidoMaterno().trim());
        }
        return sb.isEmpty() ? fallback : sb.toString();
    }

    private static String formatDayOfWeek(DayOfWeek day) {
        if (day == null) return "Día";
        return switch (day) {
            case MONDAY -> "Lunes";
            case TUESDAY -> "Martes";
            case WEDNESDAY -> "Miércoles";
            case THURSDAY -> "Jueves";
            case FRIDAY -> "Viernes";
            case SATURDAY -> "Sábado";
            case SUNDAY -> "Domingo";
        };
    }

    private static String normalizeModulo(String modulo) {
        return modulo == null || modulo.isBlank() ? "GENERAL" : modulo.trim().toUpperCase(Locale.ROOT);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return null;
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }

    private static String capitalizeFirst(String text) {
        if (text == null || text.isBlank()) return "";
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    private static String humanizeKey(String key) {
        if (key == null || key.isBlank()) return "Detalle";
        String spaced = key.replaceAll("([a-z])([A-Z])", "$1 $2").replace('_', ' ');
        return capitalizeFirst(spaced);
    }

    private static EspecificacionItem spec(String label, String value) {
        return EspecificacionItem.builder().label(label).value(value != null ? value : "N/A").build();
    }

    private String serializeMap(Map<String, Object> map) {
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception e) {
            return "{}";
        }
    }

    private Map<String, Object> deserializeMap(String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }
}
