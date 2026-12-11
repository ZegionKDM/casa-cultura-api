package CasaCulturaAPI.feature.configuracion.service;

import CasaCulturaAPI.feature.configuracion.dto.ConfiguracionInstitucionalDto;
import CasaCulturaAPI.feature.configuracion.entity.ConfiguracionInstitucional;
import CasaCulturaAPI.feature.configuracion.repository.ConfiguracionInstitucionalRepository;
import CasaCulturaAPI.shared.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ConfiguracionInstitucionalServiceImpl implements ConfiguracionInstitucionalService {

    private final ConfiguracionInstitucionalRepository repository;
    private final FileStorageService fileStorageService;

    private static final long MAX_CREDENCIAL_BYTES = 5L * 1024 * 1024;  // 5 MB
    private static final long MAX_DIPLOMA_BYTES = 10L * 1024 * 1024;    // 10 MB

    private static final String DEFAULT_NOMBRE = "Casa de la Cultura del H. Ayuntamiento de la Heroica Ciudad de Tlaxiaco";
    private static final String DEFAULT_CORTO = "Casa de la Cultura de Tlaxiaco";
    private static final String DEFAULT_DIRECCION = "Fray Lucero #1, Barrio San Diego, Heroica Ciudad de Tlaxiaco, Oax.";
    private static final String DEFAULT_TELEFONO = "953 552 0214";
    private static final String DEFAULT_CORREO = "casacultura@tlaxiaco.gob.mx";
    private static final String DEFAULT_DIRECTOR = "Dirección de Cultura y Recreación";
    private static final String DEFAULT_HORARIO = "Lunes a Viernes de 8:00 AM a 6:00 PM, Sábados de 9:00 AM a 2:00 PM";

    /**
     * Calcula automáticamente el ciclo escolar activo de acuerdo con el año actual
     * y la regla semestral:
     * - Enero a Junio (meses 1 a 6): Semestre A (ej. 2026-A)
     * - Julio a Diciembre (meses 7 a 12): Semestre B (ej. 2026-B)
     */
    public static String calcularCicloActual() {
        LocalDate hoy = LocalDate.now();
        String semestre = hoy.getMonthValue() <= 6 ? "A" : "B";
        return hoy.getYear() + "-" + semestre;
    }

    @Override
    @Transactional
    public ConfiguracionInstitucionalDto obtener() {
        ConfiguracionInstitucional config = repository.findAll().stream().findFirst()
                .orElseGet(() -> repository.save(ConfiguracionInstitucional.builder()
                        .nombreInstitucion(DEFAULT_NOMBRE)
                        .nombreCorto(DEFAULT_CORTO)
                        .direccion(DEFAULT_DIRECCION)
                        .telefono(DEFAULT_TELEFONO)
                        .correo(DEFAULT_CORREO)
                        .director(DEFAULT_DIRECTOR)
                        .horarioAtencion(DEFAULT_HORARIO)
                        .cicloActivo(calcularCicloActual())
                        .build()));

        // Si el ciclo guardado estuviera nulo o en blanco, asegurar el ciclo activo actual calculado
        if (config.getCicloActivo() == null || config.getCicloActivo().isBlank()) {
            config.setCicloActivo(calcularCicloActual());
            config = repository.save(config);
        }

        return toDto(config);
    }

    @Override
    @Transactional
    public ConfiguracionInstitucionalDto actualizar(ConfiguracionInstitucionalDto dto) {
        ConfiguracionInstitucional config = repository.findAll().stream().findFirst()
                .orElseGet(() -> ConfiguracionInstitucional.builder().build());

        config.setNombreInstitucion(dto.getNombreInstitucion().trim());
        config.setNombreCorto(dto.getNombreCorto() != null ? dto.getNombreCorto().trim() : DEFAULT_CORTO);
        config.setDireccion(dto.getDireccion() != null ? dto.getDireccion().trim() : DEFAULT_DIRECCION);
        config.setTelefono(dto.getTelefono() != null ? dto.getTelefono().trim() : DEFAULT_TELEFONO);
        config.setCorreo(dto.getCorreo() != null ? dto.getCorreo().trim() : DEFAULT_CORREO);
        config.setDirector(dto.getDirector() != null ? dto.getDirector().trim() : DEFAULT_DIRECTOR);
        config.setHorarioAtencion(dto.getHorarioAtencion() != null ? dto.getHorarioAtencion().trim() : DEFAULT_HORARIO);
        
        // Ciclo escolar activo: si viene nulo, en blanco o "AUTO", se calcula automáticamente según la fecha
        String ciclo = (dto.getCicloActivo() != null && !dto.getCicloActivo().isBlank() && !"AUTO".equalsIgnoreCase(dto.getCicloActivo().trim()))
                ? dto.getCicloActivo().trim()
                : calcularCicloActual();
        config.setCicloActivo(ciclo);

        ConfiguracionInstitucional saved = repository.save(config);
        return toDto(saved);
    }

    @Override
    @Transactional
    public ConfiguracionInstitucionalDto actualizarPlantilla(String tipo, MultipartFile archivo) {
        String normalizedTipo = normalizeTemplateType(tipo);
        long maxBytes = "diploma".equals(normalizedTipo) ? MAX_DIPLOMA_BYTES : MAX_CREDENCIAL_BYTES;

        String nuevaUrl = fileStorageService.guardarPlantilla(archivo, normalizedTipo, maxBytes);
        ConfiguracionInstitucional config = getOrCreateConfig();

        String anteriorUrl = "diploma".equals(normalizedTipo)
                ? config.getDiplomaPlantillaUrl()
                : config.getCredencialPlantillaUrl();

        if ("diploma".equals(normalizedTipo)) {
            config.setDiplomaPlantillaUrl(nuevaUrl);
        } else {
            config.setCredencialPlantillaUrl(nuevaUrl);
        }

        ConfiguracionInstitucional saved = repository.save(config);
        if (anteriorUrl != null && !anteriorUrl.isBlank() && !anteriorUrl.equals(nuevaUrl)) {
            fileStorageService.eliminarArchivo(anteriorUrl);
        }
        return toDto(saved);
    }

    @Override
    @Transactional
    public ConfiguracionInstitucionalDto restablecerPlantilla(String tipo) {
        String normalizedTipo = normalizeTemplateType(tipo);
        ConfiguracionInstitucional config = getOrCreateConfig();

        String anteriorUrl = "diploma".equals(normalizedTipo)
                ? config.getDiplomaPlantillaUrl()
                : config.getCredencialPlantillaUrl();

        if ("diploma".equals(normalizedTipo)) {
            config.setDiplomaPlantillaUrl(null);
        } else {
            config.setCredencialPlantillaUrl(null);
        }

        ConfiguracionInstitucional saved = repository.save(config);
        if (anteriorUrl != null && !anteriorUrl.isBlank()) {
            fileStorageService.eliminarArchivo(anteriorUrl);
        }
        return toDto(saved);
    }

    private ConfiguracionInstitucional getOrCreateConfig() {
        return repository.findAll().stream().findFirst()
                .orElseGet(() -> repository.save(ConfiguracionInstitucional.builder()
                        .nombreInstitucion(DEFAULT_NOMBRE)
                        .nombreCorto(DEFAULT_CORTO)
                        .direccion(DEFAULT_DIRECCION)
                        .telefono(DEFAULT_TELEFONO)
                        .correo(DEFAULT_CORREO)
                        .director(DEFAULT_DIRECTOR)
                        .horarioAtencion(DEFAULT_HORARIO)
                        .cicloActivo(calcularCicloActual())
                        .build()));
    }

    private String normalizeTemplateType(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            throw new IllegalArgumentException("Tipo de plantilla no especificado. Usa 'credencial' o 'diploma'.");
        }
        String normalized = tipo.trim().toLowerCase(Locale.ROOT);
        if (!"credencial".equals(normalized) && !"diploma".equals(normalized)) {
            throw new IllegalArgumentException("Tipo de plantilla no válido: " + tipo + ". Valores permitidos: 'credencial', 'diploma'.");
        }
        return normalized;
    }

    private ConfiguracionInstitucionalDto toDto(ConfiguracionInstitucional c) {
        return ConfiguracionInstitucionalDto.builder()
                .nombreInstitucion(c.getNombreInstitucion())
                .nombreCorto(c.getNombreCorto())
                .direccion(c.getDireccion())
                .telefono(c.getTelefono())
                .correo(c.getCorreo())
                .director(c.getDirector())
                .horarioAtencion(c.getHorarioAtencion())
                .cicloActivo(c.getCicloActivo())
                .credencialPlantillaUrl(c.getCredencialPlantillaUrl())
                .diplomaPlantillaUrl(c.getDiplomaPlantillaUrl())
                .build();
    }
}
