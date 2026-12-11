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

import java.util.List;

public interface CatalogService {
    CatalogResponse crearCurso(CursoRequest request);
    CatalogResponse actualizarCurso(Long id, CursoRequest request);
    List<CatalogResponse> listarCursos();
    CatalogResponse crearCategoria(CategoriaEdadRequest request);
    CatalogResponse actualizarCategoria(Long id, CategoriaEdadRequest request);
    List<CatalogResponse> listarCategorias();
    void eliminarCategoria(Long id);
    CatalogResponse crearOferta(OfertaCursoRequest request);
    CatalogResponse actualizarOferta(Long id, OfertaCursoRequest request);
    List<CatalogResponse> listarOfertas();
    CatalogResponse crearGrupo(GrupoRequest request);
    CatalogResponse actualizarGrupo(Long id, GrupoRequest request);
    List<CatalogResponse> listarGrupos();
    GrupoDetalleResponse obtenerDetalleGrupo(Long id);
    CatalogResponse crearHorario(HorarioRequest request);
    List<CatalogResponse> crearHorariosBatch(HorarioBatchRequest request);
    CatalogResponse actualizarHorario(Long id, HorarioRequest request);
    List<CatalogResponse> listarHorarios(Long grupoId);
    List<CatalogResponse> listarTodosHorarios();
    void eliminarHorario(Long id);
}
