package CasaCulturaAPI.feature.configuracion.service;

import CasaCulturaAPI.feature.configuracion.dto.ConfiguracionInstitucionalDto;
import org.springframework.web.multipart.MultipartFile;

public interface ConfiguracionInstitucionalService {
    ConfiguracionInstitucionalDto obtener();
    ConfiguracionInstitucionalDto actualizar(ConfiguracionInstitucionalDto dto);
    ConfiguracionInstitucionalDto actualizarPlantilla(String tipo, MultipartFile archivo);
    ConfiguracionInstitucionalDto restablecerPlantilla(String tipo);
}
