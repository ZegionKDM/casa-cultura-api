package CasaCulturaAPI.feature.docentes.service;

import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.catalogo.repository.GrupoRepository;
import CasaCulturaAPI.feature.catalogo.repository.HorarioRepository;
import CasaCulturaAPI.feature.docentes.dto.request.AsignacionDocenteRequest;
import CasaCulturaAPI.feature.docentes.dto.request.GrupoDocentesSyncRequest;
import CasaCulturaAPI.feature.docentes.dto.response.AsignacionDocenteResponse;
import CasaCulturaAPI.feature.docentes.repository.AsignacionDocenteRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.shared.entity.AsignacionDocente;
import CasaCulturaAPI.shared.entity.Docente;
import CasaCulturaAPI.shared.entity.EstadoRegistro;
import CasaCulturaAPI.shared.entity.Grupo;
import CasaCulturaAPI.shared.entity.Horario;
import CasaCulturaAPI.shared.entity.Usuario;
import CasaCulturaAPI.shared.util.ScheduleFormatUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AsignacionDocenteServiceImpl implements AsignacionDocenteService {
    private final AsignacionDocenteRepository repository;
    private final DocenteRepository docenteRepository;
    private final GrupoRepository grupoRepository;
    private final UsuarioRepository usuarioRepository;
    private final HorarioRepository horarioRepository;

    @Override
    @Transactional
    public AsignacionDocenteResponse asignar(AsignacionDocenteRequest request) {
        if (request.getFechaFin() != null && !request.getFechaInicio().isBefore(request.getFechaFin())) {
            throw new IllegalArgumentException("La fecha de inicio debe ser anterior a la fecha de fin.");
        }
        Docente docente = docenteRepository.findById(request.getDocenteId())
                .orElseThrow(() -> new ResourceNotFoundException("Docente no encontrado."));
        Grupo grupo = grupoRepository.findById(request.getGrupoId())
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));

        validarConflictoHorarioDocente(docente, grupo, request.getFechaInicio(), request.getFechaFin());

        // Permitir múltiples docentes en el mismo grupo, evitando únicamente duplicar al mismo docente
        List<AsignacionDocente> actuales = repository.findByGrupoOrderByFechaInicioDesc(grupo);
        boolean yaAsignadoMismoDocente = actuales.stream()
                .filter(x -> x.getDocente() != null && x.getDocente().getId().equals(docente.getId()))
                .anyMatch(x -> periodosSeTraslapan(
                        x.getFechaInicio(), x.getFechaFin(),
                        request.getFechaInicio(), request.getFechaFin()
                ));

        if (yaAsignadoMismoDocente) {
            throw new IllegalArgumentException("El docente ya se encuentra asignado a este grupo en el periodo indicado.");
        }

        if (grupo.getDocentes() == null) {
            grupo.setDocentes(new LinkedHashSet<>());
        }
        grupo.getDocentes().add(docente);
        grupoRepository.save(grupo);

        return toResponse(repository.save(AsignacionDocente.builder()
                .docente(docente)
                .grupo(grupo)
                .fechaInicio(request.getFechaInicio())
                .fechaFin(request.getFechaFin())
                .build()));
    }

    @Override
    @Transactional
    public List<AsignacionDocenteResponse> sincronizarDocentesGrupo(Long grupoId, GrupoDocentesSyncRequest request) {
        Grupo grupo = grupoRepository.findById(grupoId)
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));

        LocalDate fechaInicio = (request != null && request.getFechaInicio() != null)
                ? request.getFechaInicio()
                : LocalDate.now();
        LocalDate fechaFin = (request != null) ? request.getFechaFin() : null;
        if (fechaFin != null && !fechaInicio.isBefore(fechaFin)) {
            throw new IllegalArgumentException("La fecha de inicio debe ser anterior a la fecha de fin.");
        }

        List<Long> rawIds = (request != null && request.getDocenteIds() != null) ? request.getDocenteIds() : List.of();
        Set<Long> uniqueIds = new LinkedHashSet<>();
        for (Long id : rawIds) {
            if (id == null) {
                continue;
            }
            if (!uniqueIds.add(id)) {
                throw new IllegalArgumentException("No se puede asignar el mismo docente más de una vez al mismo grupo.");
            }
        }

        Set<Docente> nuevosDocentes = new LinkedHashSet<>();
        for (Long docenteId : uniqueIds) {
            Docente docente = docenteRepository.findById(docenteId)
                    .orElseThrow(() -> new ResourceNotFoundException("Docente no encontrado con ID: " + docenteId));
            validarConflictoHorarioDocente(docente, grupo, fechaInicio, fechaFin);
            nuevosDocentes.add(docente);
        }

        // Sincronizar tabla muchos-a-muchos grupo_docentes
        if (grupo.getDocentes() == null) {
            grupo.setDocentes(new LinkedHashSet<>());
        }
        grupo.getDocentes().clear();
        grupo.getDocentes().addAll(nuevosDocentes);
        grupoRepository.save(grupo);

        // Sincronizar asignacion_docente preservando las vigentes que se mantienen
        LocalDate today = LocalDate.now();
        List<AsignacionDocente> existentes = repository.findByGrupoOrderByFechaInicioDesc(grupo);
        List<AsignacionDocente> aEliminar = new ArrayList<>();
        Set<Long> yaVigentes = new LinkedHashSet<>();

        for (AsignacionDocente existing : existentes) {
            Long existingDocId = existing.getDocente() != null ? existing.getDocente().getId() : null;
            if (existingDocId == null || !uniqueIds.contains(existingDocId)) {
                aEliminar.add(existing);
            } else if (isActiveOrFuture(existing, today)) {
                if (!yaVigentes.add(existingDocId)) {
                    aEliminar.add(existing);
                }
            } else {
                aEliminar.add(existing);
            }
        }
        if (!aEliminar.isEmpty()) {
            repository.deleteAll(aEliminar);
        }

        for (Docente docente : nuevosDocentes) {
            if (!yaVigentes.contains(docente.getId())) {
                repository.save(AsignacionDocente.builder()
                        .docente(docente)
                        .grupo(grupo)
                        .fechaInicio(fechaInicio)
                        .fechaFin(fechaFin)
                        .build());
            }
        }

        return repository.findByGrupoOrderByFechaInicioDesc(grupo).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public void quitarDocenteDeGrupo(Long grupoId, Long docenteId) {
        Grupo grupo = grupoRepository.findById(grupoId)
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));

        if (grupo.getDocentes() != null && grupo.getDocentes().removeIf(d -> d.getId().equals(docenteId))) {
            grupoRepository.save(grupo);
        }

        List<AsignacionDocente> existentes = repository.findByGrupoOrderByFechaInicioDesc(grupo).stream()
                .filter(a -> a.getDocente() != null && a.getDocente().getId().equals(docenteId))
                .collect(Collectors.toList());
        if (!existentes.isEmpty()) {
            repository.deleteAll(existentes);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<AsignacionDocenteResponse> listarTodas() {
        return repository.findAll().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AsignacionDocenteResponse> listarPorGrupo(Long grupoId) {
        Grupo grupo = grupoRepository.findById(grupoId)
                .orElseThrow(() -> new ResourceNotFoundException("Grupo no encontrado."));
        return repository.findByGrupoOrderByFechaInicioDesc(grupo).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AsignacionDocenteResponse> listarPorUsuario(String nombreUsuario) {
        Usuario usuario = usuarioRepository.findByNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        Docente docente = docenteRepository.findByPersonaId(usuario.getPersona().getId())
                .orElseThrow(() -> new ResourceNotFoundException("El usuario no tiene un perfil docente."));
        LocalDate today = LocalDate.now();
        return repository.findByDocenteOrderByFechaInicioDesc(docente).stream()
                .filter(x -> isActive(x, today))
                .map(this::toResponse)
                .toList();
    }

    private void validarConflictoHorarioDocente(Docente docente, Grupo grupo, LocalDate reqInicio, LocalDate reqFin) {
        List<Horario> horariosGrupo = horarioRepository.findByGrupoId(grupo.getId());
        if (horariosGrupo.isEmpty()) {
            return;
        }
        List<AsignacionDocente> asignacionesDocente = repository.findByDocenteOrderByFechaInicioDesc(docente);
        Set<Grupo> otrosGrupos = new LinkedHashSet<>();
        for (AsignacionDocente a : asignacionesDocente) {
            if (a.getGrupo() == null
                    || a.getGrupo().getId().equals(grupo.getId())
                    || a.getGrupo().getEstado() == EstadoRegistro.INACTIVO) {
                continue;
            }
            if (periodosSeTraslapan(a.getFechaInicio(), a.getFechaFin(), reqInicio, reqFin)) {
                otrosGrupos.add(a.getGrupo());
            }
        }
        for (Grupo g : grupoRepository.findByDocentesId(docente.getId())) {
            if (!g.getId().equals(grupo.getId()) && g.getEstado() != EstadoRegistro.INACTIVO) {
                otrosGrupos.add(g);
            }
        }

        if (otrosGrupos.isEmpty()) {
            return;
        }

        List<Horario> horariosOtros = horarioRepository.findByGrupoIn(new ArrayList<>(otrosGrupos));
        for (Horario hG : horariosGrupo) {
            for (Horario hO : horariosOtros) {
                if (hG.getDia().equals(hO.getDia())
                        && hG.getHoraInicio().isBefore(hO.getHoraFin())
                        && hG.getHoraFin().isAfter(hO.getHoraInicio())) {
                    String docenteNombre = ScheduleFormatUtils.formatDocenteNombre(docente);
                    throw new IllegalArgumentException(String.format(
                            "Conflicto de horario: El docente %s ya tiene clase el %s de %s a %s en el grupo '%s'. Un mismo docente no puede impartir clases simultáneas en dos grupos.",
                            docenteNombre,
                            ScheduleFormatUtils.formatDiaEs(hO.getDia()),
                            ScheduleFormatUtils.formatHora(hO.getHoraInicio()),
                            ScheduleFormatUtils.formatHora(hO.getHoraFin()),
                            hO.getGrupo() != null ? hO.getGrupo().getNombreGrupo() : "otro grupo"
                    ));
                }
            }
        }
    }

    private boolean periodosSeTraslapan(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
        boolean aStartsBeforeBEnds = endB == null || !startA.isAfter(endB);
        boolean bStartsBeforeAEnds = endA == null || !startB.isAfter(endA);
        return aStartsBeforeBEnds && bStartsBeforeAEnds;
    }

    private boolean isActive(AsignacionDocente assignment, LocalDate date) {
        return !assignment.getFechaInicio().isAfter(date)
                && (assignment.getFechaFin() == null || !assignment.getFechaFin().isBefore(date));
    }

    private boolean isActiveOrFuture(AsignacionDocente assignment, LocalDate date) {
        return assignment.getFechaFin() == null || !assignment.getFechaFin().isBefore(date);
    }

    private AsignacionDocenteResponse toResponse(AsignacionDocente x) {
        return AsignacionDocenteResponse.builder()
                .id(x.getId())
                .docenteId(x.getDocente().getId())
                .grupoId(x.getGrupo().getId())
                .fechaInicio(x.getFechaInicio())
                .fechaFin(x.getFechaFin())
                .build();
    }
}
