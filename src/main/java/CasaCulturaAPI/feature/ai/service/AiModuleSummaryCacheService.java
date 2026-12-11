package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.config.AiCacheConfig;
import CasaCulturaAPI.feature.ai.domain.AiUserRole;
import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.asistencias.repository.AsistenciaRepository;
import CasaCulturaAPI.feature.auth.repository.RolRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.bitacora.dto.BitacoraEventoDto;
import CasaCulturaAPI.feature.bitacora.service.BitacoraService;
import CasaCulturaAPI.feature.catalogo.repository.CategoriaEdadRepository;
import CasaCulturaAPI.feature.catalogo.repository.CursoRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.HorarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.OfertaCursoRepository;
import CasaCulturaAPI.feature.docentes.repository.AsignacionDocenteRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.feature.notificaciones.repository.NotificacionLiberadaRepository;
import CasaCulturaAPI.feature.pagos.repository.PagoRepository;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.util.WorkshopBillingUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Proveedor de resúmenes de SOLO LECTURA por módulo con caché de corto TTL (3 minutos en Spring Cache / Caffeine).
 * Cada método consulta ÚNICAMENTE las tablas de su módulo específico y devuelve un snapshot compacto e inmutable
 * respetando el aislamiento estricto de rol entre SUPER_ADMIN y SUPERVISOR.
 */
@Service
@RequiredArgsConstructor
public class AiModuleSummaryCacheService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AlumnoRepository alumnoRepository;
    private final UsuarioRepository usuarioRepository;
    private final CursoRepository cursoRepository;
    private final OfertaCursoRepository ofertaCursoRepository;
    private final GrupoRepository grupoRepository;
    private final CategoriaEdadRepository categoriaEdadRepository;
    private final HorarioRepository horarioRepository;
    private final InscripcionRepository inscripcionRepository;
    private final PagoRepository pagoRepository;

    // Repositorios/servicios exclusivos de SUPER_ADMIN
    private final DocenteRepository docenteRepository;
    private final AsignacionDocenteRepository asignacionDocenteRepository;
    private final RolRepository rolRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final NotificacionLiberadaRepository notificacionLiberadaRepository;
    private final BitacoraService bitacoraService;

    public record ModuleSnapshot(
            String sectionTitle,
            String sourceLabel,
            String summaryHeader,
            List<String> detailLines
    ) {
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'alumnos'")
    public ModuleSnapshot getAlumnosSnapshot() {
        List<Alumno> alumnos = alumnoRepository.findAll();
        long activos = alumnos.stream().filter(a -> a.getEstado() != EstadoRegistro.INACTIVO).count();
        long inactivos = alumnos.size() - activos;

        String summary = String.format("Total registrados: %d (Activos: %d, Inactivos/Baja: %d)", alumnos.size(), activos, inactivos);
        List<String> lines = alumnos.stream().map(this::formatAlumnoLine).toList();
        return new ModuleSnapshot("### MÓDULO: ALUMNOS", "Alumnos", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'usuarios-alumnos'")
    public ModuleSnapshot getUsuariosAlumnosSnapshot() {
        List<Usuario> studentUsers = usuarioRepository.findAll().stream()
                .filter(u -> u.getRol() != null && "ALUMNO".equalsIgnoreCase(u.getRol().getNombre()))
                .toList();
        long activos = studentUsers.stream().filter(u -> u.getEstado() == EstadoRegistro.ACTIVO).count();
        int sinUsuario = alumnoRepository.findAlumnosSinUsuarioConPersona(EstadoRegistro.ACTIVO).size();

        String summary = String.format(
                "Cuentas de alumno registradas: %d (Activas: %d, Inactivas: %d) | Alumnos activos sin cuenta: %d",
                studentUsers.size(), activos, studentUsers.size() - activos, sinUsuario
        );
        List<String> lines = studentUsers.stream().map(this::formatUsuarioSafeLine).toList();
        return new ModuleSnapshot("### MÓDULO: USUARIOS DE ALUMNOS", "Usuarios de Alumnos", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'talleres:' + #role.name()")
    public ModuleSnapshot getTalleresSnapshot(AiUserRole role) {
        List<Curso> cursos = cursoRepository.findAll();
        List<OfertaCurso> ofertas = ofertaCursoRepository.findAll();
        List<Grupo> grupos = grupoRepository.findAll();
        List<CategoriaEdad> categorias = categoriaEdadRepository.findAll();

        long gruposActivos = grupos.stream().filter(g -> g.getEstado() != EstadoRegistro.INACTIVO).count();
        long ofertasConInscripcion = ofertas.stream()
                .filter(o -> !Boolean.FALSE.equals(o.getCobraInscripcion()))
                .count();
        String categoriasResumen = categorias.stream()
                .map(this::formatCategoriaResumen)
                .collect(Collectors.joining(", "));

        String summary = String.format(
                "Cursos/Talleres: %d | Ofertas: %d (Cobran inscripción: %d, Solo mensualidad: %d) | Grupos: %d (Activos: %d) | Categorías de edad (%d): %s",
                cursos.size(),
                ofertas.size(),
                ofertasConInscripcion,
                ofertas.size() - ofertasConInscripcion,
                grupos.size(),
                gruposActivos,
                categorias.size(),
                categoriasResumen.isBlank() ? "Ninguna" : categoriasResumen
        );

        // Estrictamente SOLO SUPER_ADMIN puede ver docentes asignados a los grupos (incluyendo 3+ docentes)
        Map<Long, Set<String>> docentesPorGrupo = Collections.emptyMap();
        if (role == AiUserRole.SUPER_ADMIN) {
            docentesPorGrupo = buildDocentesPorGrupoMap(grupos);
        }

        final Map<Long, Set<String>> teachersByGroup = docentesPorGrupo;
        List<String> lines = grupos.stream()
                .map(g -> formatGrupoLine(g, role == AiUserRole.SUPER_ADMIN, teachersByGroup))
                .toList();
        return new ModuleSnapshot("### MÓDULO: CURSOS, OFERTAS Y GRUPOS (TALLERES)", "Cursos y Talleres", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'horarios'")
    public ModuleSnapshot getHorariosSnapshot() {
        List<Horario> horarios = horarioRepository.findAll();
        String summary = String.format("Bloques de horario registrados: %d", horarios.size());
        List<String> lines = horarios.stream().map(this::formatHorarioLine).toList();
        return new ModuleSnapshot("### MÓDULO: HORARIOS", "Horarios", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'inscripciones'")
    public ModuleSnapshot getInscripcionesSnapshot() {
        List<Inscripcion> inscripciones = inscripcionRepository.findAll();
        long activas = inscripciones.stream().filter(i -> i.getEstado() == EstadoInscripcion.ACTIVA).count();
        long bajas = inscripciones.size() - activas;

        String summary = String.format("Total inscripciones: %d (Activas: %d, Baja/Inactivas: %d)", inscripciones.size(), activas, bajas);
        List<String> lines = inscripciones.stream().map(this::formatInscripcionLine).toList();
        return new ModuleSnapshot("### MÓDULO: INSCRIPCIONES", "Inscripciones", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'pagos:' + #role.name()")
    public ModuleSnapshot getPagosSnapshot(AiUserRole role) {
        List<Pago> pagos = pagoRepository.findAll();
        long pagados = pagos.stream().filter(p -> p.getEstado() == EstadoPago.PAGADO).count();
        long pendientes = pagos.stream().filter(p -> p.getEstado() == EstadoPago.PENDIENTE).count();
        long vencidos = pagos.stream().filter(p -> p.getEstado() == EstadoPago.VENCIDO).count();

        StringBuilder summary = new StringBuilder();
        summary.append(String.format("Registros de pago: %d (Pagados: %d, Pendientes: %d, Vencidos: %d)",
                pagos.size(), pagados, pendientes, vencidos));

        // Solo Super Admin recibe totales monetarios consolidados dentro del encabezado de Pagos
        if (role == AiUserRole.SUPER_ADMIN) {
            double totalRecaudado = pagos.stream()
                    .filter(p -> p.getEstado() == EstadoPago.PAGADO)
                    .mapToDouble(this::safeMonto)
                    .sum();
            double totalPendiente = pagos.stream()
                    .filter(p -> p.getEstado() == EstadoPago.PENDIENTE)
                    .mapToDouble(this::safeMonto)
                    .sum();
            double totalVencido = pagos.stream()
                    .filter(p -> p.getEstado() == EstadoPago.VENCIDO)
                    .mapToDouble(this::safeMonto)
                    .sum();
            summary.append(String.format(Locale.US,
                    "\nTotales financieros -> Recaudado (PAGADO): $%,.2f MXN | Por cobrar (PENDIENTE): $%,.2f MXN | Vencido: $%,.2f MXN",
                    totalRecaudado, totalPendiente, totalVencido));
        }

        List<String> lines = pagos.stream()
                .sorted(Comparator.comparing(Pago::getId).reversed())
                .map(this::formatPagoLine)
                .toList();

        String title = role == AiUserRole.SUPER_ADMIN ? "### MÓDULO: PAGOS" : "### MÓDULO: CONTROL OPERATIVO DE PAGOS";
        String sourceLabel = role == AiUserRole.SUPER_ADMIN ? "Pagos" : "Control de Pagos";
        return new ModuleSnapshot(title, sourceLabel, summary.toString(), List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'credenciales'")
    public ModuleSnapshot getCredencialesSnapshot() {
        List<Alumno> alumnos = alumnoRepository.findAll();
        long conCredencialQr = alumnos.stream()
                .filter(a -> a.getEstado() != EstadoRegistro.INACTIVO
                        && a.getQrCredentialHash() != null && !a.getQrCredentialHash().isBlank())
                .count();
        long alumnosInactivos = alumnos.stream()
                .filter(a -> a.getEstado() == EstadoRegistro.INACTIVO)
                .count();
        List<Inscripcion> activas = inscripcionRepository.findAll().stream()
                .filter(i -> i.getEstado() == EstadoInscripcion.ACTIVA)
                .toList();

        Map<String, Long> alumnosPorTaller = activas.stream()
                .collect(Collectors.groupingBy(i -> {
                    Grupo g = i.getGrupo();
                    if (g != null && g.getOferta() != null && g.getOferta().getCurso() != null) {
                        return g.getOferta().getCurso().getNombre();
                    }
                    return g != null ? g.getNombreGrupo() : "Taller Cultural";
                }, Collectors.counting()));

        String summary = String.format(
                "Alumnos activos con credencial QR vigente: %d | Alumnos INACTIVO/BAJA (credencial marca INACTIVO y asistencia bloqueada): %d | Inscripciones activas elegibles para diploma: %d",
                conCredencialQr, alumnosInactivos, activas.size()
        );
        List<String> lines = alumnosPorTaller.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> String.format("%s: %d alumno(s) activo(s) elegible(s) para diploma/constancia", e.getKey(), e.getValue()))
                .toList();

        return new ModuleSnapshot("### MÓDULO: CREDENCIALES QR Y DIPLOMAS", "Credenciales y Diplomas", summary, List.copyOf(lines));
    }

    // ==================== MÓDULOS EXCLUSIVOS SUPER_ADMIN ====================

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'docentes'")
    public ModuleSnapshot getDocentesSnapshot() {
        List<Docente> docentes = docenteRepository.findAll();
        List<AsignacionDocente> asignaciones = asignacionDocenteRepository.findAll();
        List<Grupo> grupos = grupoRepository.findAll();
        long activos = docentes.stream().filter(d -> d.getEstado() != EstadoRegistro.INACTIVO).count();
        int sinUsuario = docenteRepository.findDocentesSinUsuarioConPersona(EstadoRegistro.ACTIVO).size();

        Map<Long, Set<String>> gruposPorDocente = new HashMap<>();
        for (AsignacionDocente a : asignaciones) {
            if (a.getDocente() != null && a.getGrupo() != null) {
                gruposPorDocente.computeIfAbsent(a.getDocente().getId(), k -> new LinkedHashSet<>())
                        .add(a.getGrupo().getNombreGrupo());
            }
        }
        for (Grupo g : grupos) {
            if (g.getDocentes() != null) {
                for (Docente d : g.getDocentes()) {
                    if (d != null && d.getId() != null) {
                        gruposPorDocente.computeIfAbsent(d.getId(), k -> new LinkedHashSet<>())
                                .add(g.getNombreGrupo());
                    }
                }
            }
        }

        long totalVinculos = gruposPorDocente.values().stream().mapToLong(Set::size).sum();
        String summary = String.format(
                "Total docentes: %d (Activos: %d, Inactivos: %d) | Sin cuenta de usuario: %d | Asignaciones a grupos (soporta 3+ por grupo): %d",
                docentes.size(), activos, docentes.size() - activos, sinUsuario, totalVinculos
        );
        List<String> lines = docentes.stream()
                .map(d -> formatDocenteLine(d, gruposPorDocente))
                .toList();

        return new ModuleSnapshot("### MÓDULO EXCLUSIVO SUPER ADMIN: DOCENTES", "Docentes", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'usuarios'")
    public ModuleSnapshot getUsuariosSistemaSnapshot() {
        List<Usuario> usuarios = usuarioRepository.findAll();
        Map<String, Long> conteoPorRol = usuarios.stream()
                .collect(Collectors.groupingBy(
                        u -> u.getRol() != null ? u.getRol().getNombre() : "SIN_ROL",
                        Collectors.counting()
                ));
        long activos = usuarios.stream().filter(u -> u.getEstado() == EstadoRegistro.ACTIVO).count();

        String summary = String.format(
                "Total usuarios: %d (Activos: %d, Inactivos: %d) | Por rol: %s",
                usuarios.size(), activos, usuarios.size() - activos, conteoPorRol
        );
        List<String> lines = usuarios.stream().map(this::formatUsuarioSafeLine).toList();
        return new ModuleSnapshot("### MÓDULO EXCLUSIVO SUPER ADMIN: USUARIOS DEL SISTEMA", "Usuarios", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'roles'")
    public ModuleSnapshot getRolesSnapshot() {
        List<Rol> roles = rolRepository.findAll();
        String summary = String.format("Total roles definidos: %d", roles.size());
        List<String> lines = roles.stream()
                .map(r -> String.format("%s: %s", r.getNombre(), r.getDescripcion() != null ? r.getDescripcion() : "Sin descripción"))
                .toList();
        return new ModuleSnapshot("### MÓDULO EXCLUSIVO SUPER ADMIN: ROLES DEL SISTEMA", "Roles", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'asistencias'")
    public ModuleSnapshot getAsistenciasSnapshot() {
        List<Asistencia> asistencias = asistenciaRepository.findAll();
        Map<EstadoAsistencia, Long> porEstado = asistencias.stream()
                .collect(Collectors.groupingBy(Asistencia::getEstado, Collectors.counting()));

        String summary = String.format("Total registros de asistencia: %d | Desglose por estado: %s", asistencias.size(), porEstado);
        List<String> lines = asistencias.stream()
                .sorted(Comparator.comparing(Asistencia::getFecha).reversed())
                .limit(30)
                .map(a -> {
                    String alumno = a.getInscripcion() != null && a.getInscripcion().getAlumno() != null
                            ? formatNombrePersona(a.getInscripcion().getAlumno().getPersona())
                            : "Alumno";
                    String grupo = a.getInscripcion() != null && a.getInscripcion().getGrupo() != null
                            ? a.getInscripcion().getGrupo().getNombreGrupo()
                            : "Grupo";
                    return String.format("%s | %s | %s | Estado: %s", a.getFecha(), alumno, grupo, a.getEstado());
                })
                .toList();

        return new ModuleSnapshot("### MÓDULO EXCLUSIVO SUPER ADMIN: ASISTENCIAS", "Asistencias", summary, List.copyOf(lines));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'monetizacion'")
    public ModuleSnapshot getMonetizacionSnapshot() {
        List<Pago> pagos = pagoRepository.findAll();
        double totalRecaudado = pagos.stream()
                .filter(p -> p.getEstado() == EstadoPago.PAGADO)
                .mapToDouble(this::safeMonto)
                .sum();
        double totalPendiente = pagos.stream()
                .filter(p -> p.getEstado() == EstadoPago.PENDIENTE)
                .mapToDouble(this::safeMonto)
                .sum();
        double totalVencido = pagos.stream()
                .filter(p -> p.getEstado() == EstadoPago.VENCIDO)
                .mapToDouble(this::safeMonto)
                .sum();

        Map<TipoPago, Double> recaudadoPorConcepto = pagos.stream()
                .filter(p -> p.getEstado() == EstadoPago.PAGADO && p.getTipoPago() != null)
                .collect(Collectors.groupingBy(Pago::getTipoPago, Collectors.summingDouble(this::safeMonto)));

        Map<String, Double> recaudadoPorTaller = pagos.stream()
                .filter(p -> p.getEstado() == EstadoPago.PAGADO)
                .collect(Collectors.groupingBy(this::extractPagoTaller, Collectors.summingDouble(this::safeMonto)));

        String summary = String.format(
                Locale.US,
                "Total recaudado (PAGADO): $%,.2f MXN | Por cobrar (PENDIENTE): $%,.2f MXN | Adeudo vencido (VENCIDO): $%,.2f MXN",
                totalRecaudado, totalPendiente, totalVencido
        );

        List<String> lines = new ArrayList<>();
        recaudadoPorConcepto.forEach((tipo, suma) ->
                lines.add(String.format(Locale.US, "Concepto %s: $%,.2f MXN", tipo.name(), suma)));
        recaudadoPorTaller.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(12)
                .forEach(e -> lines.add(String.format(Locale.US, "Taller %s: $%,.2f MXN", e.getKey(), e.getValue())));

        return new ModuleSnapshot(
                "### MÓDULO EXCLUSIVO SUPER ADMIN: MONETIZACIÓN Y REPORTES FINANCIEROS",
                "Monetización y Reportes",
                summary,
                List.copyOf(lines)
        );
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = AiCacheConfig.AI_MODULE_SUMMARY_CACHE, key = "'bitacora'")
    public ModuleSnapshot getBitacoraSnapshot() {
        List<BitacoraEventoDto> bitacoraEventos = bitacoraService.listarEventos(null, null, null);
        List<String> events = bitacoraEventos.stream()
                .limit(15)
                .map(this::formatBitacoraEventLine)
                .toList();

        long notificacionesLiberadas = notificacionLiberadaRepository.count();
        String summary = String.format(
                "Eventos en bitácora con usuario responsable: %d | Notificaciones administrativas atendidas/liberadas: %d",
                bitacoraEventos.size(), notificacionesLiberadas
        );

        return new ModuleSnapshot(
                "### MÓDULO EXCLUSIVO SUPER ADMIN: BITÁCORA DE ACTIVIDAD",
                "Bitácora de Actividad",
                summary,
                List.copyOf(events)
        );
    }

    // ==================== FORMATTERS ====================

    private Map<Long, Set<String>> buildDocentesPorGrupoMap(List<Grupo> grupos) {
        Map<Long, Set<String>> docentesPorGrupo = new HashMap<>();
        for (Grupo g : grupos) {
            if (g.getId() != null && g.getDocentes() != null) {
                for (Docente d : g.getDocentes()) {
                    if (d != null) {
                        docentesPorGrupo.computeIfAbsent(g.getId(), k -> new LinkedHashSet<>())
                                .add(formatNombrePersona(d.getPersona()));
                    }
                }
            }
        }
        for (AsignacionDocente a : asignacionDocenteRepository.findAll()) {
            if (a.getGrupo() != null && a.getGrupo().getId() != null && a.getDocente() != null) {
                docentesPorGrupo.computeIfAbsent(a.getGrupo().getId(), k -> new LinkedHashSet<>())
                        .add(formatNombrePersona(a.getDocente().getPersona()));
            }
        }
        return docentesPorGrupo;
    }

    private String formatCategoriaResumen(CategoriaEdad c) {
        String nombre = safe(c.getNombre());
        if (c.getEdadMinima() != null && c.getEdadMaxima() != null) {
            return String.format("%s (%d-%d años)", nombre, c.getEdadMinima(), c.getEdadMaxima());
        }
        if (c.getEdadMinima() != null) {
            return String.format("%s (%d+ años)", nombre, c.getEdadMinima());
        }
        if (c.getEdadMaxima() != null) {
            return String.format("%s (hasta %d años)", nombre, c.getEdadMaxima());
        }
        return nombre;
    }

    private String formatBitacoraEventLine(BitacoraEventoDto e) {
        String fecha = e.getCreatedAt() != null ? e.getCreatedAt().format(DATETIME_FMT) : "Sin fecha";
        String responsable = e.getUsuarioNombre() != null && !e.getUsuarioNombre().isBlank()
                ? e.getUsuarioNombre()
                : BitacoraService.SISTEMA_FALLBACK_NOMBRE;
        String username = e.getUsuarioUsername() != null && !e.getUsuarioUsername().isBlank()
                ? " (@" + e.getUsuarioUsername() + ")"
                : "";
        String rol = e.getUsuarioRolLabel() != null && !e.getUsuarioRolLabel().isBlank()
                ? " [" + e.getUsuarioRolLabel() + "]"
                : "";
        return String.format("[%s] %s | %s: %s | Responsable: %s%s%s",
                fecha,
                safe(e.getModuloLabel() != null ? e.getModuloLabel() : e.getModulo()),
                safe(e.getAccion()),
                safe(e.getTitulo()),
                responsable,
                username,
                rol);
    }

    private String formatNombrePersona(Persona p) {
        if (p == null) return "Sin nombre";
        return (safe(p.getNombre()) + " " + safe(p.getApellidoPaterno()) + " " + safe(p.getApellidoMaterno()))
                .trim().replaceAll("\\s+", " ");
    }

    private String formatAlumnoLine(Alumno a) {
        Persona p = a.getPersona();
        return String.format("%s | %s | Estado: %s | Correo: %s",
                safe(a.getMatricula()),
                formatNombrePersona(p),
                a.getEstado() != null ? a.getEstado().name() : "ACTIVO",
                p != null && p.getCorreo() != null && !p.getCorreo().isBlank() ? p.getCorreo() : "Sin correo");
    }

    private String formatDocenteLine(Docente d, Map<Long, Set<String>> gruposPorDocente) {
        Persona p = d.getPersona();
        Set<String> grupos = gruposPorDocente.getOrDefault(d.getId(), Set.of());
        return String.format("%s | %s | Especialidad: %s | Estado: %s | Grupos: %s",
                d.getCodigo() != null ? d.getCodigo() : String.format("DOC-%03d", d.getId()),
                formatNombrePersona(p),
                safe(d.getEspecialidad()),
                d.getEstado() != null ? d.getEstado().name() : "ACTIVO",
                grupos.isEmpty() ? "Sin asignar" : String.join(", ", grupos));
    }

    private String formatUsuarioSafeLine(Usuario u) {
        return String.format("Usuario: %s | Rol: %s | Persona: %s | Estado: %s",
                safe(u.getNombreUsuario()),
                u.getRol() != null ? u.getRol().getNombre() : "N/A",
                formatNombrePersona(u.getPersona()),
                u.getEstado() != null ? u.getEstado().name() : "ACTIVO");
    }

    private String formatGrupoLine(Grupo g, boolean includeTeachers, Map<Long, Set<String>> docentesPorGrupo) {
        OfertaCurso oferta = g.getOferta();
        String curso = oferta != null && oferta.getCurso() != null
                ? oferta.getCurso().getNombre() : "Curso";
        String tipo = oferta != null ? safe(oferta.getTipo()) : "";
        String categoria = g.getCategoria() != null ? formatCategoriaResumen(g.getCategoria()) : "General";
        boolean cobraInsc = WorkshopBillingUtils.cobraInscripcion(oferta);
        double costoInsc = WorkshopBillingUtils.costoInscripcion(oferta);
        double costoMens = WorkshopBillingUtils.costoMensualidad(oferta);
        String cuotas = cobraInsc
                ? String.format(Locale.US, "Inscripción: Sí ($%.2f, cubre 1er mes) | Mensualidad: $%.2f", costoInsc, costoMens)
                : String.format(Locale.US, "Inscripción: No | Mensualidad: $%.2f", costoMens);

        if (includeTeachers) {
            Set<String> teachers = docentesPorGrupo.getOrDefault(g.getId(), Set.of());
            String docentesText = teachers.isEmpty()
                    ? "Sin asignar"
                    : teachers.size() + " (" + String.join(", ", teachers) + ")";
            return String.format("Grupo: %s | Taller: %s (%s) | Categoría: %s | %s | Docentes: %s | Estado: %s",
                    safe(g.getNombreGrupo()), curso, tipo, categoria, cuotas, docentesText, g.getEstado());
        }
        return String.format("Grupo: %s | Taller: %s (%s) | Categoría: %s | %s | Estado: %s",
                safe(g.getNombreGrupo()), curso, tipo, categoria, cuotas, g.getEstado());
    }

    private String formatHorarioLine(Horario h) {
        String grupo = h.getGrupo() != null ? h.getGrupo().getNombreGrupo() : "Grupo";
        String curso = h.getGrupo() != null && h.getGrupo().getOferta() != null && h.getGrupo().getOferta().getCurso() != null
                ? h.getGrupo().getOferta().getCurso().getNombre() : "Taller";
        return String.format("%s (%s) | %s %s - %s",
                grupo, curso, formatDaySpanish(h.getDia()), h.getHoraInicio(), h.getHoraFin());
    }

    private String formatInscripcionLine(Inscripcion i) {
        String alumno = i.getAlumno() != null
                ? safe(i.getAlumno().getMatricula()) + " " + formatNombrePersona(i.getAlumno().getPersona())
                : "Alumno";
        String grupo = i.getGrupo() != null ? i.getGrupo().getNombreGrupo() : "Grupo";
        return String.format("%s -> %s | Fecha: %s | Estado: %s",
                alumno, grupo, i.getFechaInscripcion(), i.getEstado());
    }

    private String formatPagoLine(Pago p) {
        String folio = p.getReferencia() != null && !p.getReferencia().isBlank()
                ? p.getReferencia() : "ID-" + p.getId();
        String alumno = p.getInscripcion() != null && p.getInscripcion().getAlumno() != null
                ? safe(p.getInscripcion().getAlumno().getMatricula()) + " " + formatNombrePersona(p.getInscripcion().getAlumno().getPersona())
                : "Alumno";
        return String.format(Locale.US, "Folio: %s | %s | Taller: %s | Concepto: %s (%s) | Monto: $%,.2f MXN | Estado: %s | Fecha pago: %s",
                folio,
                alumno,
                extractPagoTaller(p),
                p.getTipoPago(),
                safe(p.getPeriodo()),
                safeMonto(p),
                p.getEstado(),
                p.getFechaPago() != null ? p.getFechaPago().format(DATE_FMT) : "Pendiente");
    }

    private String extractPagoTaller(Pago p) {
        if (p.getInscripcion() != null && p.getInscripcion().getGrupo() != null) {
            Grupo g = p.getInscripcion().getGrupo();
            if (g.getOferta() != null && g.getOferta().getCurso() != null) {
                return g.getOferta().getCurso().getNombre() + " - " + g.getNombreGrupo();
            }
            return g.getNombreGrupo();
        }
        return "Taller Cultural";
    }

    private double safeMonto(Pago p) {
        return CasaCulturaAPI.shared.util.WorkshopBillingUtils.resolveMonto(p);
    }

    private String formatDaySpanish(DayOfWeek day) {
        if (day == null) return "";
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

    private String safe(String value) {
        return value != null ? value.trim() : "";
    }
}
