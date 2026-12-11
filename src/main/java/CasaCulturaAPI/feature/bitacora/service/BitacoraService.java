package CasaCulturaAPI.feature.bitacora.service;

import CasaCulturaAPI.feature.bitacora.dto.BitacoraEventoDto;

import java.util.List;
import java.util.Map;

public interface BitacoraService {

    String SISTEMA_FALLBACK_NOMBRE = "Sistema / Registro previo";
    String SISTEMA_ROL = "SISTEMA";

    void registrarEvento(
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
    );

    List<BitacoraEventoDto> listarEventos(String modulo, String accion, String query);
}
