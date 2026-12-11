package CasaCulturaAPI.feature.docentes.service;

import CasaCulturaAPI.feature.docentes.dto.request.AsignacionDocenteRequest;
import CasaCulturaAPI.feature.docentes.dto.request.GrupoDocentesSyncRequest;
import CasaCulturaAPI.feature.docentes.dto.response.AsignacionDocenteResponse;

import java.util.List;

public interface AsignacionDocenteService {
    AsignacionDocenteResponse asignar(AsignacionDocenteRequest request);
    List<AsignacionDocenteResponse> sincronizarDocentesGrupo(Long grupoId, GrupoDocentesSyncRequest request);
    void quitarDocenteDeGrupo(Long grupoId, Long docenteId);
    List<AsignacionDocenteResponse> listarTodas();
    List<AsignacionDocenteResponse> listarPorGrupo(Long grupoId);
    List<AsignacionDocenteResponse> listarPorUsuario(String nombreUsuario);
}
