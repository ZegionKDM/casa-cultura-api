package CasaCulturaAPI.feature.catalogo.service;

import CasaCulturaAPI.feature.alumnos.dto.request.*;
import CasaCulturaAPI.feature.asistencias.dto.request.*;
import CasaCulturaAPI.feature.auth.dto.request.*;
import CasaCulturaAPI.feature.catalogo.dto.request.*;
import CasaCulturaAPI.feature.docentes.dto.request.*;
import CasaCulturaAPI.feature.inscripciones.dto.request.*;
import CasaCulturaAPI.feature.pagos.dto.request.*;
import CasaCulturaAPI.feature.catalogo.dto.response.CatalogResponse;
import CasaCulturaAPI.feature.catalogo.dto.response.GrupoDetalleResponse;
import CasaCulturaAPI.feature.docentes.dto.request.GrupoDocentesSyncRequest;
import CasaCulturaAPI.feature.docentes.service.AsignacionDocenteService;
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
import CasaCulturaAPI.feature.bitacora.service.BitacoraService;
import CasaCulturaAPI.feature.catalogo.service.CatalogService;
import CasaCulturaAPI.shared.util.ScheduleFormatUtils;
import CasaCulturaAPI.shared.util.WorkshopBillingUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CatalogServiceImpl implements CatalogService {
    private final CursoRepository cursoRepository;
    private final CategoriaEdadRepository categoriaRepository;
    private final OfertaCursoRepository ofertaRepository;
    private final GrupoRepository grupoRepository;
    private final HorarioRepository horarioRepository;
    private final AsignacionDocenteRepository asignacionDocenteRepository;
    private final InscripcionRepository inscripcionRepository;
    private final AsignacionDocenteService asignacionDocenteService;
    private final BitacoraService bitacoraService;

    @Override @Transactional
    public CatalogResponse crearCurso(CursoRequest request) {
        if (cursoRepository.existsByNombreIgnoreCase(request.getNombre())) throw new IllegalArgumentException("El curso ya existe.");
        return curso(cursoRepository.save(Curso.builder().nombre(request.getNombre()).build()));
    }
    @Override @Transactional
    public CatalogResponse actualizarCurso(Long id, CursoRequest request) {
        Curso curso = cursoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Curso no encontrado."));
        if (!curso.getNombre().equalsIgnoreCase(request.getNombre())
                && cursoRepository.existsByNombreIgnoreCase(request.getNombre())) {
            throw new IllegalArgumentException("El curso ya existe.");
        }
        curso.setNombre(request.getNombre());
        return curso(cursoRepository.save(curso));
    }
    @Override @Transactional(readOnly = true)
    public List<CatalogResponse> listarCursos() { return cursoRepository.findAll().stream().map(this::curso).toList(); }
    @Override @Transactional
    public CatalogResponse crearCategoria(CategoriaEdadRequest request) {
        String nombre = request.getNombre().trim();
        validateAgeCategoryRange(request);
        if (categoriaRepository.existsByNombreIgnoreCase(nombre)) throw new IllegalArgumentException("La categoría ya existe.");
        return categoria(categoriaRepository.save(CategoriaEdad.builder()
                .nombre(nombre)
                .edadMinima(request.getEdadMinima())
                .edadMaxima(request.getEdadMaxima())
                .build()));
    }
    @Override @Transactional
    public CatalogResponse actualizarCategoria(Long id, CategoriaEdadRequest request) {
        String nombre = request.getNombre().trim();
        validateAgeCategoryRange(request);
        CategoriaEdad categoria = categoriaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada."));
        if (!categoria.getNombre().equalsIgnoreCase(nombre)
                && categoriaRepository.existsByNombreIgnoreCase(nombre)) {
            throw new IllegalArgumentException("La categoría ya existe.");
        }
        categoria.setNombre(nombre);
        categoria.setEdadMinima(request.getEdadMinima());
        categoria.setEdadMaxima(request.getEdadMaxima());
        return categoria(categoriaRepository.save(categoria));
    }
    @Override @Transactional(readOnly = true)
    public List<CatalogResponse> listarCategorias() { return categoriaRepository.findAll().stream().map(this::categoria).toList(); }
    @Override @Transactional
    public void eliminarCategoria(Long id) {
        CategoriaEdad categoria = categoriaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada."));
        long gruposAsociados = grupoRepository.countByCategoriaId(id);
        if (gruposAsociados > 0) {
            throw new IllegalArgumentException(String.format(
                    "No se puede eliminar la categoría '%s' porque está asignada a %d grupo(s) de talleres activos.",
                    categoria.getNombre(), gruposAsociados
            ));
        }
        categoriaRepository.delete(categoria);
    }
    @Override @Transactional
    public CatalogResponse crearOferta(OfertaCursoRequest request) {
        validateOfferDates(request);
        Curso curso = cursoRepository.findById(request.getCursoId()).orElseThrow(() -> new ResourceNotFoundException("Curso no encontrado."));
        boolean cobraInscripcion = request.getCobraInscripcion() != null
                ? request.getCobraInscripcion()
                : WorkshopBillingUtils.DEFAULT_COBRA_INSCRIPCION;
        BigDecimal costoInscripcion = resolveCostoInscripcion(cobraInscripcion, request.getCostoInscripcion());
        BigDecimal costoMensualidad = resolveCostoMensualidad(request.getCostoMensualidad());
        OfertaCurso saved = ofertaRepository.save(OfertaCurso.builder()
                .curso(curso)
                .tipo(request.getTipo())
                .fechaInicio(request.getFechaInicio())
                .fechaFin(request.getFechaFin())
                .cobraInscripcion(cobraInscripcion)
                .costoInscripcion(costoInscripcion)
                .costoMensualidad(costoMensualidad)
                .build());
        bitacoraService.registrarEvento(
                "GRUPOS",
                "ALTA DE OFERTA DE TALLER",
                "CREACION",
                saved.getId(),
                curso.getNombre() + " (" + saved.getTipo() + ")",
                "Vigencia: " + saved.getFechaInicio() + " a " + saved.getFechaFin(),
                "creó la oferta del taller " + curso.getNombre(),
                "OFE-#" + saved.getId(),
                "ACTIVA",
                Map.of("taller", curso.getNombre(), "cobraInscripcion", cobraInscripcion, "costoMensualidad", costoMensualidad.toPlainString())
        );
        return oferta(saved);
    }
    @Override @Transactional
    public CatalogResponse actualizarOferta(Long id, OfertaCursoRequest request) {
        validateOfferDates(request);
        OfertaCurso oferta = ofertaRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Oferta no encontrada."));
        Curso curso = cursoRepository.findById(request.getCursoId())
                .orElseThrow(() -> new ResourceNotFoundException("Curso no encontrado."));
        boolean cobraInscripcion = request.getCobraInscripcion() != null
                ? request.getCobraInscripcion()
                : WorkshopBillingUtils.cobraInscripcion(oferta);
        BigDecimal costoInscripcion = request.getCostoInscripcion() != null || request.getCobraInscripcion() != null
                ? resolveCostoInscripcion(cobraInscripcion, request.getCostoInscripcion())
                : WorkshopBillingUtils.costoInscripcionDecimal(oferta);
        BigDecimal costoMensualidad = request.getCostoMensualidad() != null
                ? resolveCostoMensualidad(request.getCostoMensualidad())
                : WorkshopBillingUtils.costoMensualidadDecimal(oferta);
        oferta.setCurso(curso);
        oferta.setTipo(request.getTipo());
        oferta.setFechaInicio(request.getFechaInicio());
        oferta.setFechaFin(request.getFechaFin());
        oferta.setCobraInscripcion(cobraInscripcion);
        oferta.setCostoInscripcion(costoInscripcion);
        oferta.setCostoMensualidad(costoMensualidad);
        OfertaCurso saved = ofertaRepository.save(oferta);
        bitacoraService.registrarEvento(
                "GRUPOS",
                "ACTUALIZACIÓN DE TALLER",
                "ACTUALIZACION",
                saved.getId(),
                curso.getNombre() + " (" + saved.getTipo() + ")",
                "Vigencia: " + saved.getFechaInicio() + " a " + saved.getFechaFin(),
                "actualizó las características del taller " + curso.getNombre(),
                "OFE-#" + saved.getId(),
                "ACTIVA",
                Map.of("taller", curso.getNombre(), "cobraInscripcion", cobraInscripcion, "costoMensualidad", costoMensualidad.toPlainString())
        );
        return oferta(saved);
    }
    @Override @Transactional(readOnly = true)
    public List<CatalogResponse> listarOfertas() { return ofertaRepository.findAll().stream().map(this::oferta).toList(); }
    @Override @Transactional
    public CatalogResponse crearGrupo(GrupoRequest request) {
        OfertaCurso oferta = ofertaRepository.findById(request.getOfertaId()).orElseThrow(() -> new ResourceNotFoundException("Oferta no encontrada."));
        CategoriaEdad categoria = categoriaRepository.findById(request.getCategoriaId()).orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada."));
        Grupo saved = grupoRepository.save(Grupo.builder()
                .oferta(oferta)
                .categoria(categoria)
                .nombreGrupo(request.getNombreGrupo().trim())
                .build());
        if (request.getDocenteIds() != null && !request.getDocenteIds().isEmpty()) {
            GrupoDocentesSyncRequest sync = new GrupoDocentesSyncRequest();
            sync.setDocenteIds(request.getDocenteIds());
            sync.setFechaInicio(oferta.getFechaInicio() != null ? oferta.getFechaInicio() : LocalDate.now());
            sync.setFechaFin(oferta.getFechaFin());
            asignacionDocenteService.sincronizarDocentesGrupo(saved.getId(), sync);
            saved = grupoRepository.findById(saved.getId()).orElse(saved);
        }
        String cursoNombre = oferta.getCurso() != null ? oferta.getCurso().getNombre() : "Taller Cultural";
        bitacoraService.registrarEvento(
                "GRUPOS",
                "CONFIGURACIÓN DE GRUPO",
                "CREACION",
                saved.getId(),
                saved.getNombreGrupo(),
                "Taller: " + cursoNombre + " · Categoría: " + categoria.getNombre(),
                "creó el grupo " + saved.getNombreGrupo() + " (" + cursoNombre + ")",
                "GRP-#" + saved.getId(),
                saved.getEstado() != null ? saved.getEstado().name() : "ACTIVO",
                Map.of("nombreGrupo", saved.getNombreGrupo(), "taller", cursoNombre, "categoria", categoria.getNombre())
        );
        return grupo(saved);
    }
    @Override @Transactional
    public CatalogResponse actualizarGrupo(Long id, GrupoRequest request) {
        Grupo grupo = grupoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));
        OfertaCurso oferta = ofertaRepository.findById(request.getOfertaId())
                .orElseThrow(() -> new ResourceNotFoundException("Oferta no encontrada."));
        CategoriaEdad categoria = categoriaRepository.findById(request.getCategoriaId())
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada."));
        grupo.setOferta(oferta);
        grupo.setCategoria(categoria);
        grupo.setNombreGrupo(request.getNombreGrupo().trim());
        Grupo saved = grupoRepository.save(grupo);
        if (request.getDocenteIds() != null) {
            GrupoDocentesSyncRequest sync = new GrupoDocentesSyncRequest();
            sync.setDocenteIds(request.getDocenteIds());
            sync.setFechaInicio(LocalDate.now());
            sync.setFechaFin(oferta.getFechaFin());
            asignacionDocenteService.sincronizarDocentesGrupo(saved.getId(), sync);
            saved = grupoRepository.findById(saved.getId()).orElse(saved);
        }
        String cursoNombre = oferta.getCurso() != null ? oferta.getCurso().getNombre() : "Taller Cultural";
        bitacoraService.registrarEvento(
                "GRUPOS",
                "ACTUALIZACIÓN DE GRUPO",
                "ACTUALIZACION",
                saved.getId(),
                saved.getNombreGrupo(),
                "Taller: " + cursoNombre + " · Categoría: " + categoria.getNombre(),
                "actualizó el grupo " + saved.getNombreGrupo() + " (" + cursoNombre + ")",
                "GRP-#" + saved.getId(),
                saved.getEstado() != null ? saved.getEstado().name() : "ACTIVO",
                Map.of("nombreGrupo", saved.getNombreGrupo(), "taller", cursoNombre, "categoria", categoria.getNombre())
        );
        return grupo(saved);
    }
    @Override @Transactional(readOnly = true)
    public List<CatalogResponse> listarGrupos() { return grupoRepository.findAll().stream().map(this::grupo).toList(); }
    @Override @Transactional(readOnly = true)
    public GrupoDetalleResponse obtenerDetalleGrupo(Long id) {
        Grupo g = grupoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));

        OfertaCurso oferta = g.getOferta();
        Curso curso = oferta != null ? oferta.getCurso() : null;
        CategoriaEdad categoria = g.getCategoria();

        List<GrupoDetalleResponse.HorarioItem> horarios = horarioRepository.findByGrupoId(g.getId()).stream()
                .sorted(Comparator.comparing(Horario::getDia).thenComparing(Horario::getHoraInicio))
                .map(h -> GrupoDetalleResponse.HorarioItem.builder()
                        .id(h.getId())
                        .dia(h.getDia())
                        .horaInicio(h.getHoraInicio())
                        .horaFin(h.getHoraFin())
                        .build())
                .toList();

        List<Docente> docentesActivos = resolverDocentesActivosDeGrupo(g);
        List<GrupoDetalleResponse.DocenteItem> docentes = docentesActivos.stream()
                .map(d -> {
                    Persona p = d.getPersona();
                    String nombre = p != null ? p.getNombre() : "";
                    String apPat = p != null ? p.getApellidoPaterno() : "";
                    String apMat = p != null ? p.getApellidoMaterno() : "";
                    String fullName = String.join(" ",
                            nombre != null ? nombre : "",
                            apPat != null ? apPat : "",
                            apMat != null ? apMat : "").trim().replaceAll("\\s+", " ");
                    return GrupoDetalleResponse.DocenteItem.builder()
                            .id(d.getId())
                            .codigo(d.getCodigo())
                            .nombre(nombre)
                            .apellidoPaterno(apPat)
                            .apellidoMaterno(apMat)
                            .nombreCompleto(fullName.isBlank() ? "Docente" : fullName)
                            .especialidad(d.getEspecialidad())
                            .correo(p != null ? p.getCorreo() : null)
                            .telefono(p != null ? p.getTelefono() : null)
                            .fotoUrl(p != null ? p.getFotoUrl() : null)
                            .build();
                })
                .toList();

        List<GrupoDetalleResponse.AlumnoInscritoItem> alumnos = inscripcionRepository.findByGrupoId(g.getId()).stream()
                .sorted(Comparator.comparing(
                        (Inscripcion i) -> i.getEstado() == EstadoInscripcion.ACTIVA ? 0 : 1
                ).thenComparing(i -> {
                    Persona p = i.getAlumno() != null ? i.getAlumno().getPersona() : null;
                    return p != null && p.getNombre() != null ? p.getNombre().toLowerCase() : "";
                }))
                .map(i -> {
                    Alumno al = i.getAlumno();
                    Persona p = al != null ? al.getPersona() : null;
                    String nombre = p != null ? p.getNombre() : "";
                    String apPat = p != null ? p.getApellidoPaterno() : "";
                    String apMat = p != null ? p.getApellidoMaterno() : "";
                    String fullName = String.join(" ",
                            nombre != null ? nombre : "",
                            apPat != null ? apPat : "",
                            apMat != null ? apMat : "").trim().replaceAll("\\s+", " ");
                    return GrupoDetalleResponse.AlumnoInscritoItem.builder()
                            .inscripcionId(i.getId())
                            .alumnoId(al != null ? al.getId() : null)
                            .matricula(al != null ? al.getMatricula() : null)
                            .nombre(nombre)
                            .apellidoPaterno(apPat)
                            .apellidoMaterno(apMat)
                            .nombreCompleto(fullName.isBlank() ? "Alumno" : fullName)
                            .estado(i.getEstado() != null ? i.getEstado().name() : EstadoInscripcion.ACTIVA.name())
                            .fechaInscripcion(i.getFechaInscripcion())
                            .fotoUrl(p != null ? p.getFotoUrl() : null)
                            .build();
                })
                .toList();

        return GrupoDetalleResponse.builder()
                .id(g.getId())
                .nombreGrupo(g.getNombreGrupo())
                .estado(g.getEstado() != null ? g.getEstado().name() : EstadoRegistro.ACTIVO.name())
                .cursoId(curso != null ? curso.getId() : null)
                .tallerNombre(curso != null ? curso.getNombre() : null)
                .ofertaId(oferta != null ? oferta.getId() : null)
                .cicloTipo(oferta != null ? oferta.getTipo() : null)
                .cicloFechaInicio(oferta != null ? oferta.getFechaInicio() : null)
                .cicloFechaFin(oferta != null ? oferta.getFechaFin() : null)
                .cobraInscripcion(WorkshopBillingUtils.cobraInscripcion(oferta))
                .costoInscripcion(WorkshopBillingUtils.costoInscripcionDecimal(oferta))
                .costoMensualidad(WorkshopBillingUtils.costoMensualidadDecimal(oferta))
                .categoriaId(categoria != null ? categoria.getId() : null)
                .categoriaNombre(categoria != null ? categoria.getNombre() : null)
                .edadMinima(categoria != null ? categoria.getEdadMinima() : null)
                .edadMaxima(categoria != null ? categoria.getEdadMaxima() : null)
                .horarios(horarios)
                .docentes(docentes)
                .alumnos(alumnos)
                .build();
    }
    @Override @Transactional
    public CatalogResponse crearHorario(HorarioRequest request) {
        if (!request.getHoraInicio().isBefore(request.getHoraFin())) {
            throw new IllegalArgumentException("La hora de inicio debe ser anterior a la hora de fin.");
        }
        Grupo grupo = grupoRepository.findById(request.getGrupoId())
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));

        List<Horario> existentes = horarioRepository.findByGrupoId(grupo.getId());
        Horario conflictoGrupo = existentes.stream()
                .filter(h -> h.getDia().equals(request.getDia())
                        && request.getHoraInicio().isBefore(h.getHoraFin())
                        && request.getHoraFin().isAfter(h.getHoraInicio()))
                .findFirst()
                .orElse(null);
        if (conflictoGrupo != null) {
            throw new IllegalArgumentException(String.format(
                    "El grupo '%s' ya cuenta con un horario el %s de %s a %s que se empalma con %s - %s.",
                    grupo.getNombreGrupo(),
                    ScheduleFormatUtils.formatDiaEs(request.getDia()),
                    ScheduleFormatUtils.formatHora(conflictoGrupo.getHoraInicio()),
                    ScheduleFormatUtils.formatHora(conflictoGrupo.getHoraFin()),
                    ScheduleFormatUtils.formatHora(request.getHoraInicio()),
                    ScheduleFormatUtils.formatHora(request.getHoraFin())
            ));
        }

        validarConflictoDocente(grupo, request.getDia(), request.getHoraInicio(), request.getHoraFin(), null);

        Horario saved = horarioRepository.save(Horario.builder().grupo(grupo).dia(request.getDia())
                .horaInicio(request.getHoraInicio()).horaFin(request.getHoraFin()).build());
        String diaEs = ScheduleFormatUtils.formatDiaEs(saved.getDia());
        String rango = ScheduleFormatUtils.formatHora(saved.getHoraInicio()) + " - " + ScheduleFormatUtils.formatHora(saved.getHoraFin());
        bitacoraService.registrarEvento(
                "HORARIOS",
                "ASIGNACIÓN DE HORARIO",
                "CREACION",
                saved.getId(),
                diaEs + " · " + rango,
                "Grupo: " + grupo.getNombreGrupo(),
                "asignó horario " + diaEs + " (" + rango + ") al grupo " + grupo.getNombreGrupo(),
                "HOR-#" + saved.getId(),
                "VIGENTE",
                Map.of("grupo", grupo.getNombreGrupo(), "dia", saved.getDia().name(), "diaEs", diaEs, "horaInicio", saved.getHoraInicio().toString(), "horaFin", saved.getHoraFin().toString())
        );
        return horario(saved);
    }
    @Override @Transactional
    public List<CatalogResponse> crearHorariosBatch(HorarioBatchRequest request) {
        Grupo grupo = grupoRepository.findById(request.getGrupoId())
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));

        List<HorarioSlotRequest> effectiveSlots = new ArrayList<>();
        if (request.getSlots() != null && !request.getSlots().isEmpty()) {
            effectiveSlots.addAll(request.getSlots());
        }
        if (request.getDias() != null && !request.getDias().isEmpty()
                && request.getHoraInicio() != null && request.getHoraFin() != null) {
            effectiveSlots.add(new HorarioSlotRequest(request.getDias(), request.getHoraInicio(), request.getHoraFin()));
        }

        if (effectiveSlots.isEmpty()) {
            throw new IllegalArgumentException("Debe especificar al menos un día y horario.");
        }

        List<Horario> horariosExistentes = horarioRepository.findByGrupoId(grupo.getId());
        List<Horario> nuevosParaGuardar = new ArrayList<>();

        for (HorarioSlotRequest slot : effectiveSlots) {
            if (!slot.getHoraInicio().isBefore(slot.getHoraFin())) {
                throw new IllegalArgumentException(String.format(
                        "La hora de inicio (%s) debe ser anterior a la hora de fin (%s).",
                        ScheduleFormatUtils.formatHora(slot.getHoraInicio()),
                        ScheduleFormatUtils.formatHora(slot.getHoraFin())
                ));
            }
            if (slot.getDias() == null || slot.getDias().isEmpty()) {
                throw new IllegalArgumentException("Cada bloque debe tener al menos un día seleccionado.");
            }

            for (DayOfWeek dia : slot.getDias()) {
                String diaEs = ScheduleFormatUtils.formatDiaEs(dia);
                Horario conflictoGrupo = horariosExistentes.stream()
                        .filter(h -> h.getDia().equals(dia)
                                && slot.getHoraInicio().isBefore(h.getHoraFin())
                                && slot.getHoraFin().isAfter(h.getHoraInicio()))
                        .findFirst()
                        .orElse(null);
                if (conflictoGrupo != null) {
                    throw new IllegalArgumentException(String.format(
                            "El grupo '%s' ya cuenta con un horario el %s de %s a %s que se empalma con %s - %s.",
                            grupo.getNombreGrupo(),
                            diaEs,
                            ScheduleFormatUtils.formatHora(conflictoGrupo.getHoraInicio()),
                            ScheduleFormatUtils.formatHora(conflictoGrupo.getHoraFin()),
                            ScheduleFormatUtils.formatHora(slot.getHoraInicio()),
                            ScheduleFormatUtils.formatHora(slot.getHoraFin())
                    ));
                }

                boolean internalOverlap = nuevosParaGuardar.stream().anyMatch(h ->
                        h.getDia().equals(dia) &&
                        slot.getHoraInicio().isBefore(h.getHoraFin()) &&
                        slot.getHoraFin().isAfter(h.getHoraInicio())
                );
                if (internalOverlap) {
                    throw new IllegalArgumentException(String.format(
                            "Conflicto interno: se especificó más de un horario simultáneo para el %s (%s - %s).",
                            diaEs,
                            ScheduleFormatUtils.formatHora(slot.getHoraInicio()),
                            ScheduleFormatUtils.formatHora(slot.getHoraFin())
                    ));
                }

                validarConflictoDocente(grupo, dia, slot.getHoraInicio(), slot.getHoraFin(), null);

                nuevosParaGuardar.add(Horario.builder()
                        .grupo(grupo)
                        .dia(dia)
                        .horaInicio(slot.getHoraInicio())
                        .horaFin(slot.getHoraFin())
                        .build());
            }
        }

        List<Horario> savedList = horarioRepository.saveAll(nuevosParaGuardar);
        for (Horario saved : savedList) {
            String diaEs = ScheduleFormatUtils.formatDiaEs(saved.getDia());
            String rango = ScheduleFormatUtils.formatHora(saved.getHoraInicio()) + " - " + ScheduleFormatUtils.formatHora(saved.getHoraFin());
            bitacoraService.registrarEvento(
                    "HORARIOS",
                    "ASIGNACIÓN DE HORARIO",
                    "CREACION",
                    saved.getId(),
                    diaEs + " · " + rango,
                    "Grupo: " + grupo.getNombreGrupo(),
                    "asignó horario " + diaEs + " (" + rango + ") al grupo " + grupo.getNombreGrupo(),
                    "HOR-#" + saved.getId(),
                    "VIGENTE",
                    Map.of("grupo", grupo.getNombreGrupo(), "dia", saved.getDia().name(), "diaEs", diaEs, "horaInicio", saved.getHoraInicio().toString(), "horaFin", saved.getHoraFin().toString())
            );
        }
        return savedList.stream().map(this::horario).toList();
    }
    @Override @Transactional
    public CatalogResponse actualizarHorario(Long id, HorarioRequest request) {
        if (!request.getHoraInicio().isBefore(request.getHoraFin())) {
            throw new IllegalArgumentException("La hora de inicio debe ser anterior a la hora de fin.");
        }
        Horario horario = horarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Horario no encontrado."));
        Grupo grupo = grupoRepository.findById(request.getGrupoId())
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));

        List<Horario> existentes = horarioRepository.findByGrupoId(grupo.getId());
        Horario conflictoGrupo = existentes.stream()
                .filter(h -> !h.getId().equals(id)
                        && h.getDia().equals(request.getDia())
                        && request.getHoraInicio().isBefore(h.getHoraFin())
                        && request.getHoraFin().isAfter(h.getHoraInicio()))
                .findFirst()
                .orElse(null);
        if (conflictoGrupo != null) {
            throw new IllegalArgumentException(String.format(
                    "El grupo '%s' ya cuenta con un horario el %s de %s a %s que se empalma con %s - %s.",
                    grupo.getNombreGrupo(),
                    ScheduleFormatUtils.formatDiaEs(request.getDia()),
                    ScheduleFormatUtils.formatHora(conflictoGrupo.getHoraInicio()),
                    ScheduleFormatUtils.formatHora(conflictoGrupo.getHoraFin()),
                    ScheduleFormatUtils.formatHora(request.getHoraInicio()),
                    ScheduleFormatUtils.formatHora(request.getHoraFin())
            ));
        }

        validarConflictoDocente(grupo, request.getDia(), request.getHoraInicio(), request.getHoraFin(), id);

        horario.setGrupo(grupo);
        horario.setDia(request.getDia());
        horario.setHoraInicio(request.getHoraInicio());
        horario.setHoraFin(request.getHoraFin());
        Horario saved = horarioRepository.save(horario);
        String diaEs = ScheduleFormatUtils.formatDiaEs(saved.getDia());
        String rango = ScheduleFormatUtils.formatHora(saved.getHoraInicio()) + " - " + ScheduleFormatUtils.formatHora(saved.getHoraFin());
        bitacoraService.registrarEvento(
                "HORARIOS",
                "ACTUALIZACIÓN DE HORARIO",
                "ACTUALIZACION",
                saved.getId(),
                diaEs + " · " + rango,
                "Grupo: " + grupo.getNombreGrupo(),
                "actualizó el horario " + diaEs + " (" + rango + ") del grupo " + grupo.getNombreGrupo(),
                "HOR-#" + saved.getId(),
                "VIGENTE",
                Map.of("grupo", grupo.getNombreGrupo(), "dia", saved.getDia().name(), "diaEs", diaEs, "horaInicio", saved.getHoraInicio().toString(), "horaFin", saved.getHoraFin().toString())
        );
        return horario(saved);
    }
    @Override @Transactional(readOnly = true)
    public List<CatalogResponse> listarHorarios(Long grupoId) { return horarioRepository.findByGrupoId(grupoId).stream().map(this::horario).toList(); }
    @Override @Transactional(readOnly = true)
    public List<CatalogResponse> listarTodosHorarios() { return horarioRepository.findAll().stream().map(this::horario).toList(); }
    @Override @Transactional
    public void eliminarHorario(Long id) {
        Horario horario = horarioRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Horario no encontrado."));
        String grupoNombre = horario.getGrupo() != null ? horario.getGrupo().getNombreGrupo() : "Grupo";
        String dia = horario.getDia() != null ? horario.getDia().name() : "";
        String diaEs = ScheduleFormatUtils.formatDiaEs(horario.getDia());
        String rango = ScheduleFormatUtils.formatHora(horario.getHoraInicio()) + " - " + ScheduleFormatUtils.formatHora(horario.getHoraFin());
        horarioRepository.delete(horario);
        bitacoraService.registrarEvento(
                "HORARIOS",
                "ELIMINACIÓN DE HORARIO",
                "ELIMINACION",
                id,
                diaEs + " · " + rango,
                "Grupo: " + grupoNombre,
                "eliminó el horario " + diaEs + " (" + rango + ") del grupo " + grupoNombre,
                "HOR-#" + id,
                "ELIMINADO",
                Map.of("grupo", grupoNombre, "dia", dia, "diaEs", diaEs, "rango", rango)
        );
    }

    private void validarConflictoDocente(Grupo grupo, DayOfWeek dia, LocalTime horaInicio, LocalTime horaFin, Long horarioIdIgnorado) {
        LocalDate today = LocalDate.now();
        List<Docente> docentesActivos = resolverDocentesActivosDeGrupo(grupo);
        if (docentesActivos.isEmpty()) {
            return;
        }

        for (Docente docente : docentesActivos) {
            Set<Grupo> otrosGrupos = new LinkedHashSet<>();
            for (Grupo g : grupoRepository.findByDocentesId(docente.getId())) {
                if (!g.getId().equals(grupo.getId()) && g.getEstado() != EstadoRegistro.INACTIVO) {
                    otrosGrupos.add(g);
                }
            }
            List<AsignacionDocente> asignacionesDocente = asignacionDocenteRepository.findByDocenteOrderByFechaInicioDesc(docente);
            for (AsignacionDocente a : asignacionesDocente) {
                if (a.getGrupo() == null
                        || a.getGrupo().getId().equals(grupo.getId())
                        || a.getGrupo().getEstado() == EstadoRegistro.INACTIVO) {
                    continue;
                }
                if (a.getFechaFin() == null || !a.getFechaFin().isBefore(today)) {
                    otrosGrupos.add(a.getGrupo());
                }
            }

            if (otrosGrupos.isEmpty()) {
                continue;
            }

            List<Horario> horariosOtros = horarioRepository.findByGrupoIn(new ArrayList<>(otrosGrupos));
            for (Horario h : horariosOtros) {
                if (horarioIdIgnorado != null && h.getId().equals(horarioIdIgnorado)) {
                    continue;
                }
                if (h.getDia().equals(dia) && horaInicio.isBefore(h.getHoraFin()) && horaFin.isAfter(h.getHoraInicio())) {
                    String docenteNombre = ScheduleFormatUtils.formatDocenteNombre(docente);
                    String grupoOtroNombre = h.getGrupo() != null ? h.getGrupo().getNombreGrupo() : "otro grupo";
                    throw new IllegalArgumentException(String.format(
                            "Conflicto de horario: El docente %s ya tiene clase el %s de %s a %s en el grupo '%s'. Un mismo docente no puede impartir clases simultáneas en dos grupos.",
                            docenteNombre,
                            ScheduleFormatUtils.formatDiaEs(dia),
                            ScheduleFormatUtils.formatHora(h.getHoraInicio()),
                            ScheduleFormatUtils.formatHora(h.getHoraFin()),
                            grupoOtroNombre
                    ));
                }
            }
        }
    }

    private List<Docente> resolverDocentesActivosDeGrupo(Grupo grupo) {
        Map<Long, Docente> docentesById = new LinkedHashMap<>();
        if (grupo.getDocentes() != null) {
            for (Docente d : grupo.getDocentes()) {
                if (d != null && d.getId() != null) {
                    docentesById.putIfAbsent(d.getId(), d);
                }
            }
        }
        LocalDate today = LocalDate.now();
        List<AsignacionDocente> asignacionesGrupo = asignacionDocenteRepository.findByGrupoOrderByFechaInicioDesc(grupo);
        for (AsignacionDocente a : asignacionesGrupo) {
            if (a.getDocente() != null && a.getDocente().getId() != null
                    && (a.getFechaFin() == null || !a.getFechaFin().isBefore(today))) {
                docentesById.putIfAbsent(a.getDocente().getId(), a.getDocente());
            }
        }
        return new ArrayList<>(docentesById.values());
    }

    private void validateAgeCategoryRange(CategoriaEdadRequest request) {
        Integer min = request.getEdadMinima();
        Integer max = request.getEdadMaxima();
        if (min != null && (min < 0 || min > 120)) {
            throw new IllegalArgumentException("La edad mínima debe estar entre 0 y 120 años.");
        }
        if (max != null && (max < 0 || max > 120)) {
            throw new IllegalArgumentException("La edad máxima debe estar entre 0 y 120 años.");
        }
        if (min != null && max != null && min > max) {
            throw new IllegalArgumentException("La edad mínima no puede ser mayor que la edad máxima.");
        }
    }

    private void validateOfferDates(OfertaCursoRequest request) {
        if (!request.getFechaInicio().isBefore(request.getFechaFin())) {
            throw new IllegalArgumentException("La fecha de inicio debe ser anterior a la fecha de fin.");
        }
        if (request.getCostoInscripcion() != null && request.getCostoInscripcion().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El costo de inscripción no puede ser negativo.");
        }
        if (request.getCostoMensualidad() != null && request.getCostoMensualidad().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("El costo de mensualidad no puede ser negativo.");
        }
    }

    private BigDecimal resolveCostoInscripcion(boolean cobraInscripcion, BigDecimal requested) {
        if (!cobraInscripcion) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal value = requested != null ? requested : WorkshopBillingUtils.DEFAULT_COSTO_INSCRIPCION;
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal resolveCostoMensualidad(BigDecimal requested) {
        BigDecimal value = requested != null ? requested : WorkshopBillingUtils.DEFAULT_COSTO_MENSUALIDAD;
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private CatalogResponse curso(Curso x) { return CatalogResponse.builder().id(x.getId()).nombre(x.getNombre()).build(); }
    private CatalogResponse categoria(CategoriaEdad x) {
        return CatalogResponse.builder()
                .id(x.getId())
                .nombre(x.getNombre())
                .edadMinima(x.getEdadMinima())
                .edadMaxima(x.getEdadMaxima())
                .build();
    }
    private CatalogResponse oferta(OfertaCurso x) {
        return CatalogResponse.builder()
                .id(x.getId())
                .cursoId(x.getCurso().getId())
                .tipo(x.getTipo())
                .fechaInicio(x.getFechaInicio())
                .fechaFin(x.getFechaFin())
                .cobraInscripcion(WorkshopBillingUtils.cobraInscripcion(x))
                .costoInscripcion(WorkshopBillingUtils.costoInscripcionDecimal(x))
                .costoMensualidad(WorkshopBillingUtils.costoMensualidadDecimal(x))
                .build();
    }
    private CatalogResponse grupo(Grupo x) {
        List<Docente> docentesActivos = resolverDocentesActivosDeGrupo(x);
        List<Long> docenteIds = docentesActivos.stream().map(Docente::getId).toList();
        List<CatalogResponse.DocenteResumen> docentes = docentesActivos.stream()
                .map(d -> {
                    Persona p = d.getPersona();
                    return CatalogResponse.DocenteResumen.builder()
                            .id(d.getId())
                            .nombre(p != null ? p.getNombre() : null)
                            .apellidoPaterno(p != null ? p.getApellidoPaterno() : null)
                            .apellidoMaterno(p != null ? p.getApellidoMaterno() : null)
                            .especialidad(d.getEspecialidad())
                            .codigo(d.getCodigo())
                            .fotoUrl(p != null ? p.getFotoUrl() : null)
                            .build();
                })
                .toList();

        return CatalogResponse.builder()
                .id(x.getId())
                .ofertaId(x.getOferta() != null ? x.getOferta().getId() : null)
                .categoriaId(x.getCategoria() != null ? x.getCategoria().getId() : null)
                .nombreGrupo(x.getNombreGrupo())
                .docenteIds(docenteIds)
                .docentes(docentes)
                .build();
    }
    private CatalogResponse horario(Horario x) {
        return CatalogResponse.builder()
                .id(x.getId())
                .grupoId(x.getGrupo() != null ? x.getGrupo().getId() : null)
                .dia(x.getDia())
                .horaInicio(x.getHoraInicio())
                .horaFin(x.getHoraFin())
                .build();
    }
}
