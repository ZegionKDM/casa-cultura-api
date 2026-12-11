package CasaCulturaAPI.feature.configuracion.service;

import CasaCulturaAPI.feature.configuracion.dto.ConfiguracionInstitucionalDto;
import CasaCulturaAPI.feature.configuracion.entity.ConfiguracionInstitucional;
import CasaCulturaAPI.feature.configuracion.repository.ConfiguracionInstitucionalRepository;
import CasaCulturaAPI.feature.configuracion.util.DocumentTemplateDefaults;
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
        ConfiguracionInstitucional config = getOrCreateConfig();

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
        config.setNombreCorto(dto.getNombreCorto() != null ? dto.getNombreCorto().trim() : DocumentTemplateDefaults.DEFAULT_NOMBRE_CORTO);
        config.setDireccion(dto.getDireccion() != null ? dto.getDireccion().trim() : DocumentTemplateDefaults.DEFAULT_DIRECCION);
        config.setTelefono(dto.getTelefono() != null ? dto.getTelefono().trim() : DocumentTemplateDefaults.DEFAULT_TELEFONO);
        config.setCorreo(dto.getCorreo() != null ? dto.getCorreo().trim() : DocumentTemplateDefaults.DEFAULT_CORREO);
        config.setDirector(dto.getDirector() != null ? dto.getDirector().trim() : DocumentTemplateDefaults.DEFAULT_DIRECTOR);
        config.setHorarioAtencion(dto.getHorarioAtencion() != null ? dto.getHorarioAtencion().trim() : DocumentTemplateDefaults.DEFAULT_HORARIO);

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
        boolean isDiploma = DocumentTemplateDefaults.TIPO_DIPLOMA.equals(normalizedTipo);
        long maxBytes = isDiploma
                ? DocumentTemplateDefaults.MAX_DIPLOMA_BYTES
                : DocumentTemplateDefaults.MAX_CREDENCIAL_BYTES;

        String nuevaUrl = fileStorageService.guardarPlantilla(archivo, normalizedTipo, maxBytes);
        ConfiguracionInstitucional config = getOrCreateConfig();

        String anteriorUrl = isDiploma
                ? config.getDiplomaPlantillaUrl()
                : config.getCredencialPlantillaUrl();

        if (isDiploma) {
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
        boolean isDiploma = DocumentTemplateDefaults.TIPO_DIPLOMA.equals(normalizedTipo);
        ConfiguracionInstitucional config = getOrCreateConfig();

        String anteriorUrl = isDiploma
                ? config.getDiplomaPlantillaUrl()
                : config.getCredencialPlantillaUrl();

        // Restaura exclusivamente la plantilla solicitada al valor original de fábrica, sin afectar la otra
        if (isDiploma) {
            config.setDiplomaPlantillaUrl(DocumentTemplateDefaults.DEFAULT_DIPLOMA_PLANTILLA_URL);
        } else {
            config.setCredencialPlantillaUrl(DocumentTemplateDefaults.DEFAULT_CREDENCIAL_PLANTILLA_URL);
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
                        .nombreInstitucion(DocumentTemplateDefaults.DEFAULT_NOMBRE_INSTITUCION)
                        .nombreCorto(DocumentTemplateDefaults.DEFAULT_NOMBRE_CORTO)
                        .direccion(DocumentTemplateDefaults.DEFAULT_DIRECCION)
                        .telefono(DocumentTemplateDefaults.DEFAULT_TELEFONO)
                        .correo(DocumentTemplateDefaults.DEFAULT_CORREO)
                        .director(DocumentTemplateDefaults.DEFAULT_DIRECTOR)
                        .horarioAtencion(DocumentTemplateDefaults.DEFAULT_HORARIO)
                        .cicloActivo(calcularCicloActual())
                        .credencialPlantillaUrl(DocumentTemplateDefaults.DEFAULT_CREDENCIAL_PLANTILLA_URL)
                        .diplomaPlantillaUrl(DocumentTemplateDefaults.DEFAULT_DIPLOMA_PLANTILLA_URL)
                        .build()));
    }

    private String normalizeTemplateType(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            throw new IllegalArgumentException("Tipo de plantilla no especificado. Usa 'credencial' o 'diploma'.");
        }
        String normalized = tipo.trim().toLowerCase(Locale.ROOT);
        if (!DocumentTemplateDefaults.TIPO_CREDENCIAL.equals(normalized)
                && !DocumentTemplateDefaults.TIPO_DIPLOMA.equals(normalized)) {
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
