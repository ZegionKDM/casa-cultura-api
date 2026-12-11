package CasaCulturaAPI.feature.auth.service;

import CasaCulturaAPI.feature.auth.dto.request.CrearUsuarioDirectoRequest;
import CasaCulturaAPI.feature.auth.dto.request.PasswordChangeRequest;
import CasaCulturaAPI.feature.auth.dto.request.PasswordResetRequest;
import CasaCulturaAPI.feature.auth.dto.request.UsuarioRequest;
import CasaCulturaAPI.feature.auth.dto.request.UsuarioUpdateRequest;
import CasaCulturaAPI.feature.auth.dto.response.UsuarioResponse;

import java.util.List;
import java.util.Map;

public interface UsuarioAccountService {
    UsuarioResponse crear(UsuarioRequest request);
    UsuarioResponse actualizar(Long id, UsuarioUpdateRequest request);
    UsuarioResponse obtenerPorNombre(String nombreUsuario);
    List<UsuarioResponse> listar();
    void desactivar(Long id);
    void activar(Long id);
    void eliminar(Long id);
    void cambiarPassword(String nombreUsuario, PasswordChangeRequest request);
    void resetPassword(Long id, PasswordResetRequest request);

    UsuarioResponse crearUsuarioParaAlumno(Long alumnoId, CrearUsuarioDirectoRequest request);
    UsuarioResponse crearUsuarioParaDocente(Long docenteId, CrearUsuarioDirectoRequest request);
    Map<String, Object> listarPersonasSinUsuario();
}
