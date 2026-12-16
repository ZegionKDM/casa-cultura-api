package CasaCulturaAPI.feature.alumnos.service;

import CasaCulturaAPI.exception.ResourceNotFoundException;
import CasaCulturaAPI.feature.alumnos.dto.request.AlumnoRequest;
import CasaCulturaAPI.feature.alumnos.dto.response.AlumnoCredentialResponse;
import CasaCulturaAPI.feature.alumnos.dto.response.AlumnoImportResultResponse;
import CasaCulturaAPI.feature.alumnos.dto.response.AlumnoResponse;
import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.alumnos.util.SpreadsheetUtils;
import CasaCulturaAPI.feature.asistencias.repository.AsistenciaRepository;
import CasaCulturaAPI.feature.auth.repository.UsuarioRepository;
import CasaCulturaAPI.feature.bitacora.service.BitacoraService;
import CasaCulturaAPI.feature.docentes.repository.AsignacionDocenteRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.feature.pagos.repository.PagoRepository;
import CasaCulturaAPI.shared.entity.*;
import CasaCulturaAPI.shared.repository.PersonaRepository;
import CasaCulturaAPI.util.CredentialHash;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AlumnoServiceImpl implements AlumnoService {
    private static final Pattern MATRICULA_PATTERN = Pattern.compile("^ALU-(\\d{4})-(\\d+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern CURP_PATTERN = Pattern.compile("^[A-Z0-9]{18}$");

    private final AlumnoRepository alumnoRepository;
    private final PersonaRepository personaRepository;
    private final AsignacionDocenteRepository asignacionRepository;
    private final DocenteRepository docenteRepository;
    private final InscripcionRepository inscripcionRepository;
    private final PagoRepository pagoRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final UsuarioRepository usuarioRepository;
    private final CasaCulturaAPI.shared.service.FileStorageService fileStorageService;
    private final PlatformTransactionManager transactionManager;
    private final BitacoraService bitacoraService;

    @Override
    @Transactional(readOnly = true)
    public String calcularSiguienteMatricula() {
        int currentYear = LocalDate.now().getYear();
        long maxSeq = 0;
        for (Alumno existing : alumnoRepository.findAll()) {
            String mat = existing.getMatricula();
            if (mat == null || mat.isBlank()) {
                continue;
            }
            Matcher matcher = MATRICULA_PATTERN.matcher(mat.trim());
            if (matcher.matches()) {
                try {
                    int year = Integer.parseInt(matcher.group(1));
                    if (year == currentYear) {
                        long seq = Long.parseLong(matcher.group(2));
                        if (seq > maxSeq) {
                            maxSeq = seq;
                        }
                    }
                } catch (NumberFormatException ignored) {
                    // Ignorar matrículas con formato numérico atípico
                }
            }
        }
        long nextSeq = maxSeq + 1;
        String candidate = String.format("ALU-%d-%04d", currentYear, nextSeq);
        while (alumnoRepository.existsByMatriculaIgnoreCase(candidate)) {
            nextSeq++;
            candidate = String.format("ALU-%d-%04d", currentYear, nextSeq);
        }
        return candidate;
    }

    @Override
    @Transactional
    public AlumnoCredentialResponse crear(AlumnoRequest request) {
        String matricula = request.getMatricula();
        if (matricula == null || matricula.isBlank()) {
            matricula = calcularSiguienteMatricula();
        } else if (alumnoRepository.existsByMatriculaIgnoreCase(matricula.trim())) {
            throw new IllegalArgumentException("La matrícula ya existe.");
        } else {
            matricula = matricula.trim();
        }

        String curp = normalizeCurp(request.getCurp());

        Persona persona = personaRepository.save(Persona.builder()
                .nombre(request.getNombre())
                .apellidoPaterno(request.getApellidoPaterno())
                .apellidoMaterno(request.getApellidoMaterno())
                .fechaNacimiento(request.getFechaNacimiento())
                .telefono(request.getTelefono())
                .direccion(request.getDireccion())
                .correo(request.getCorreo())
                .curp(curp)
                .fotoUrl(request.getFotoUrl())
                .build());
        String credential = canonicalQrCredential(matricula);
        Alumno alumno = alumnoRepository.save(Alumno.builder()
                .persona(persona)
                .matricula(matricula)
                .qrCredentialHash(CredentialHash.sha256(credential))
                .estado(EstadoRegistro.ACTIVO)
                .build());

        String nombreCompleto = formatNombreAlumno(persona);
        Map<String, Object> detalles = new LinkedHashMap<>();
        detalles.put("matricula", alumno.getMatricula());
        detalles.put("nombreCompleto", nombreCompleto);
        detalles.put("curp", persona.getCurp() != null ? persona.getCurp() : "No registrada");
        detalles.put("correo", persona.getCorreo());
        detalles.put("telefono", persona.getTelefono());
        bitacoraService.registrarEvento(
                "ALUMNOS",
                "ALTA DE ALUMNO",
                "CREACION",
                alumno.getId(),
                nombreCompleto,
                "Matrícula: " + alumno.getMatricula() + " · Expediente escolar registrado",
                "realizó el registro del alumno " + nombreCompleto + " (" + alumno.getMatricula() + ")",
                alumno.getMatricula(),
                alumno.getEstado().name(),
                detalles
        );

        return AlumnoCredentialResponse.builder()
                .alumno(toResponse(alumno))
                .qrCredential(credential)
                .build();
    }

    @Override
    public AlumnoImportResultResponse importarMasivo(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new IllegalArgumentException("Debes seleccionar un archivo Excel (.xlsx) o CSV (.csv) para importar.");
        }
        String originalName = archivo.getOriginalFilename() != null ? archivo.getOriginalFilename().trim().toLowerCase(Locale.ROOT) : "";
        boolean isXlsx = originalName.endsWith(".xlsx");
        boolean isCsv = originalName.endsWith(".csv");
        if (!isXlsx && !isCsv) {
            throw new IllegalArgumentException("Formato no soportado. Sube un archivo con extensión .xlsx o .csv.");
        }

        List<SpreadsheetUtils.ParsedRow> parsedRows;
        try {
            parsedRows = isXlsx
                    ? SpreadsheetUtils.readXlsx(archivo.getInputStream())
                    : SpreadsheetUtils.readCsv(archivo.getInputStream());
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalArgumentException("No fue posible leer el archivo proporcionado.");
        }

        if (parsedRows.size() < 2) {
            throw new IllegalArgumentException("El archivo no contiene filas de alumnos para importar (solo encabezados o está vacío).");
        }

        Map<String, Integer> headerIndex = mapHeaders(parsedRows.get(0).cells());
        List<String> missingColumns = new ArrayList<>();
        for (String requiredCol : List.of("nombres", "apellido_paterno", "fecha_nacimiento", "correo", "telefono", "direccion")) {
            if (!headerIndex.containsKey(requiredCol)) {
                missingColumns.add(requiredCol);
            }
        }
        if (!missingColumns.isEmpty()) {
            throw new IllegalArgumentException("Faltan columnas obligatorias en el encabezado: " + String.join(", ", missingColumns)
                    + ". Descarga la plantilla oficial para respetar el formato exacto.");
        }

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        List<AlumnoImportResultResponse.AlumnoImportadoItem> creados = new ArrayList<>();
        List<AlumnoImportResultResponse.FilaErrorItem> errores = new ArrayList<>();
        Set<String> seenEmailsInFile = new HashSet<>();
        Set<String> seenCurpsInFile = new HashSet<>();
        int totalProcesadas = 0;

        for (int i = 1; i < parsedRows.size(); i++) {
            SpreadsheetUtils.ParsedRow row = parsedRows.get(i);
            List<String> cells = row.cells();
            boolean isEmptyRow = cells.stream().allMatch(c -> c == null || c.isBlank());
            if (isEmptyRow) {
                continue;
            }
            totalProcesadas++;

            String nombres = getCell(cells, headerIndex.get("nombres"));
            String apellidoPaterno = getCell(cells, headerIndex.get("apellido_paterno"));
            String apellidoMaterno = getCell(cells, headerIndex.get("apellido_materno"));
            String fechaNacRaw = getCell(cells, headerIndex.get("fecha_nacimiento"));
            String curpRaw = getCell(cells, headerIndex.get("curp"));
            String correoRaw = getCell(cells, headerIndex.get("correo"));
            String telefonoRaw = getCell(cells, headerIndex.get("telefono"));
            String direccion = getCell(cells, headerIndex.get("direccion"));

            String nombreRef = String.join(" ", nombres, apellidoPaterno, apellidoMaterno).trim().replaceAll("\\s+", " ");
            if (nombreRef.isBlank()) {
                nombreRef = !correoRaw.isBlank() ? correoRaw : "Fila " + row.rowNumber();
            }

            List<String> rowErrors = new ArrayList<>();
            if (nombres.isBlank()) {
                rowErrors.add("El campo 'nombres' es obligatorio");
            } else if (nombres.length() > 80) {
                rowErrors.add("El campo 'nombres' supera los 80 caracteres");
            }

            if (apellidoPaterno.isBlank()) {
                rowErrors.add("El campo 'apellido_paterno' es obligatorio");
            } else if (apellidoPaterno.length() > 80) {
                rowErrors.add("El campo 'apellido_paterno' supera los 80 caracteres");
            }

            if (apellidoMaterno.length() > 80) {
                rowErrors.add("El campo 'apellido_materno' supera los 80 caracteres");
            }

            LocalDate fechaNacimiento = null;
            if (fechaNacRaw.isBlank()) {
                rowErrors.add("El campo 'fecha_nacimiento' es obligatorio");
            } else {
                try {
                    fechaNacimiento = SpreadsheetUtils.parseExcelOrTextDate(fechaNacRaw);
                    if (fechaNacimiento == null || !fechaNacimiento.isBefore(LocalDate.now())) {
                        rowErrors.add("La fecha de nacimiento debe ser anterior a hoy");
                    }
                } catch (Exception ex) {
                    rowErrors.add(ex.getMessage());
                }
            }

            String correo = correoRaw.trim().toLowerCase(Locale.ROOT);
            if (correo.isBlank()) {
                rowErrors.add("El campo 'correo' es obligatorio");
            } else if (correo.length() > 160 || !EMAIL_PATTERN.matcher(correo).matches()) {
                rowErrors.add("El correo electrónico '" + correoRaw + "' no tiene un formato válido");
            }

            String curp = normalizeCurp(curpRaw);
            if (curp != null && !CURP_PATTERN.matcher(curp).matches()) {
                rowErrors.add("La CURP '" + curpRaw + "' debe tener exactamente 18 caracteres alfanuméricos");
            }

            String telefono = telefonoRaw.replaceAll("[^0-9]", "");
            if (telefono.isBlank()) {
                rowErrors.add("El campo 'telefono' es obligatorio");
            } else if (telefono.length() != 10) {
                rowErrors.add("El teléfono debe tener exactamente 10 dígitos numéricos");
            }

            if (direccion.isBlank()) {
                rowErrors.add("El campo 'direccion' es obligatorio");
            } else if (direccion.length() < 5 || direccion.length() > 255) {
                rowErrors.add("La dirección debe tener entre 5 y 255 caracteres");
            }

            if (!correo.isBlank() && seenEmailsInFile.contains(correo)) {
                rowErrors.add("Correo duplicado dentro del mismo archivo (" + correo + ")");
            }
            if (curp != null && seenCurpsInFile.contains(curp)) {
                rowErrors.add("CURP duplicada dentro del mismo archivo (" + curp + ")");
            }

            if (!rowErrors.isEmpty()) {
                errores.add(AlumnoImportResultResponse.FilaErrorItem.builder()
                        .fila(row.rowNumber())
                        .nombreReferencia(nombreRef)
                        .motivo(String.join("; ", rowErrors))
                        .build());
                continue;
            }

            final LocalDate parsedBirthDate = fechaNacimiento;
            final String finalNombreRef = nombreRef;
            try {
                AlumnoImportResultResponse.AlumnoImportadoItem createdItem = txTemplate.execute(status -> {
                    if (personaRepository.existsByCorreoIgnoreCase(correo)) {
                        throw new IllegalArgumentException("Ya existe un registro con el correo '" + correo + "'.");
                    }
                    if (curp != null && personaRepository.existsByCurpIgnoreCase(curp)) {
                        throw new IllegalArgumentException("Ya existe un registro con la CURP '" + curp + "'.");
                    }

                    String matricula = calcularSiguienteMatricula();
                    Persona persona = personaRepository.save(Persona.builder()
                            .nombre(nombres)
                            .apellidoPaterno(apellidoPaterno)
                            .apellidoMaterno(apellidoMaterno.isBlank() ? null : apellidoMaterno)
                            .fechaNacimiento(parsedBirthDate)
                            .telefono(telefono)
                            .direccion(direccion)
                            .correo(correo)
                            .curp(curp)
                            .build());

                    String credential = canonicalQrCredential(matricula);
                    Alumno alumno = alumnoRepository.save(Alumno.builder()
                            .persona(persona)
                            .matricula(matricula)
                            .qrCredentialHash(CredentialHash.sha256(credential))
                            .estado(EstadoRegistro.ACTIVO)
                            .build());

                    return AlumnoImportResultResponse.AlumnoImportadoItem.builder()
                            .fila(row.rowNumber())
                            .id(alumno.getId())
                            .matricula(alumno.getMatricula())
                            .nombreCompleto(finalNombreRef)
                            .correo(persona.getCorreo())
                            .curp(persona.getCurp())
                            .estado(alumno.getEstado().name())
                            .build();
                });

                if (createdItem != null) {
                    creados.add(createdItem);
                    seenEmailsInFile.add(correo);
                    if (curp != null) {
                        seenCurpsInFile.add(curp);
                    }
                }
            } catch (Exception ex) {
                errores.add(AlumnoImportResultResponse.FilaErrorItem.builder()
                        .fila(row.rowNumber())
                        .nombreReferencia(finalNombreRef)
                        .motivo(ex.getMessage() != null ? ex.getMessage() : "Error al registrar la fila.")
                        .build());
            }
        }

        if (!creados.isEmpty()) {
            Map<String, Object> resumenDetalles = new LinkedHashMap<>();
            resumenDetalles.put("archivo", archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "importacion");
            resumenDetalles.put("totalFilas", totalProcesadas);
            resumenDetalles.put("importados", creados.size());
            resumenDetalles.put("errores", errores.size());
            bitacoraService.registrarEvento(
                    "ALUMNOS",
                    "IMPORTACIÓN MASIVA DE ALUMNOS",
                    "IMPORTACION",
                    null,
                    "Carga masiva: " + creados.size() + " alumno(s) importado(s)",
                    "Archivo: " + (archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "Excel/CSV")
                            + " · Filas procesadas: " + totalProcesadas + " · Errores: " + errores.size(),
                    "realizó una importación masiva de " + creados.size() + " alumno(s) desde "
                            + (archivo.getOriginalFilename() != null ? archivo.getOriginalFilename() : "archivo Excel/CSV"),
                    "IMP-ALU-" + creados.size(),
                    errores.isEmpty() ? "COMPLETADO" : "PARCIAL",
                    resumenDetalles
            );
        }

        return AlumnoImportResultResponse.builder()
                .totalFilas(totalProcesadas)
                .importados(creados.size())
                .erroresCount(errores.size())
                .alumnosCreados(creados)
                .errores(errores)
                .build();
    }

    @Override
    public byte[] generarPlantillaImportacion(String formato) {
        String fmt = formato != null ? formato.trim().toLowerCase(Locale.ROOT) : "xlsx";
        if ("csv".equals(fmt)) {
            return SpreadsheetUtils.buildCsvTemplate();
        }
        try {
            return SpreadsheetUtils.buildXlsxTemplate();
        } catch (IOException e) {
            throw new IllegalStateException("No fue posible generar la plantilla Excel de importación.", e);
        }
    }

    @Override
    @Transactional
    public AlumnoCredentialResponse regenerarCredential(Long id) {
        Alumno alumno = find(id);
        if (alumno.getMatricula() == null || alumno.getMatricula().isBlank()) {
            alumno.setMatricula(calcularSiguienteMatricula());
        }
        String credential = canonicalQrCredential(alumno.getMatricula());
        String expectedHash = CredentialHash.sha256(credential);
        if (!expectedHash.equals(alumno.getQrCredentialHash())) {
            alumno.setQrCredentialHash(expectedHash);
            alumno = alumnoRepository.save(alumno);
        }
        return AlumnoCredentialResponse.builder()
                .alumno(toResponse(alumno))
                .qrCredential(credential)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AlumnoResponse> listar() {
        return alumnoRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AlumnoResponse> listarPorDocente(String nombreUsuario) {
        Usuario usuario = usuarioRepository.findByNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        Docente docente = docenteRepository.findByPersonaId(usuario.getPersona().getId())
                .orElseThrow(() -> new ResourceNotFoundException("El usuario no tiene un perfil docente."));
        LocalDate today = LocalDate.now();
        List<Long> groupIds = asignacionRepository.findByDocenteOrderByFechaInicioDesc(docente).stream()
                .filter(x -> !x.getFechaInicio().isAfter(today)
                        && (x.getFechaFin() == null || !x.getFechaFin().isBefore(today)))
                .map(x -> x.getGrupo().getId())
                .distinct()
                .toList();
        if (groupIds.isEmpty()) {
            return List.of();
        }
        return inscripcionRepository.findByGrupoIdInAndEstado(groupIds, EstadoInscripcion.ACTIVA)
                .stream()
                .map(Inscripcion::getAlumno)
                .distinct()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AlumnoResponse obtener(Long id) {
        return toResponse(find(id));
    }

    @Override
    @Transactional
    public AlumnoResponse actualizar(Long id, AlumnoRequest request) {
        Alumno alumno = find(id);
        // La matrícula es inmutable: no se permite modificar una vez asignada
        if (alumno.getMatricula() == null || alumno.getMatricula().isBlank()) {
            alumno.setMatricula(calcularSiguienteMatricula());
        }
        String expectedQrHash = CredentialHash.sha256(canonicalQrCredential(alumno.getMatricula()));
        if (!expectedQrHash.equals(alumno.getQrCredentialHash())) {
            alumno.setQrCredentialHash(expectedQrHash);
        }

        Persona persona = alumno.getPersona();
        persona.setNombre(request.getNombre());
        persona.setApellidoPaterno(request.getApellidoPaterno());
        persona.setApellidoMaterno(request.getApellidoMaterno());
        persona.setFechaNacimiento(request.getFechaNacimiento());
        persona.setTelefono(request.getTelefono());
        persona.setDireccion(request.getDireccion());
        persona.setCorreo(request.getCorreo());
        if (request.getCurp() != null) {
            persona.setCurp(normalizeCurp(request.getCurp()));
        }
        persona.setFotoUrl(request.getFotoUrl());
        personaRepository.save(persona);
        alumno.setUpdatedAt(java.time.LocalDateTime.now());
        Alumno saved = alumnoRepository.save(alumno);

        String nombreCompleto = formatNombreAlumno(persona);
        Map<String, Object> detalles = new LinkedHashMap<>();
        detalles.put("matricula", saved.getMatricula());
        detalles.put("nombreCompleto", nombreCompleto);
        detalles.put("correo", persona.getCorreo());
        detalles.put("telefono", persona.getTelefono());
        bitacoraService.registrarEvento(
                "ALUMNOS",
                "ACTUALIZACIÓN DE ALUMNO",
                "ACTUALIZACION",
                saved.getId(),
                nombreCompleto,
                "Matrícula: " + saved.getMatricula() + " · Datos del expediente actualizados",
                "actualizó los datos del alumno " + nombreCompleto + " (" + saved.getMatricula() + ")",
                saved.getMatricula(),
                saved.getEstado().name(),
                detalles
        );

        return toResponse(saved);
    }

    @Override
    @Transactional
    public void desactivar(Long id) {
        Alumno alumno = find(id);
        alumno.setEstado(EstadoRegistro.INACTIVO);
        alumnoRepository.save(alumno);

        String nombreCompleto = formatNombreAlumno(alumno.getPersona());
        bitacoraService.registrarEvento(
                "ALUMNOS",
                "BAJA DE ALUMNO",
                "ELIMINACION",
                alumno.getId(),
                nombreCompleto,
                "Matrícula: " + alumno.getMatricula() + " · Estado actualizado a INACTIVO",
                "dio de baja al alumno " + nombreCompleto + " (" + alumno.getMatricula() + ")",
                alumno.getMatricula(),
                EstadoRegistro.INACTIVO.name(),
                Map.of("matricula", alumno.getMatricula(), "estado", EstadoRegistro.INACTIVO.name())
        );
    }

    @Override
    @Transactional
    public void activar(Long id) {
        Alumno alumno = find(id);
        alumno.setEstado(EstadoRegistro.ACTIVO);
        alumnoRepository.save(alumno);

        String nombreCompleto = formatNombreAlumno(alumno.getPersona());
        bitacoraService.registrarEvento(
                "ALUMNOS",
                "REACTIVACIÓN DE ALUMNO",
                "ACTUALIZACION",
                alumno.getId(),
                nombreCompleto,
                "Matrícula: " + alumno.getMatricula() + " · Estado actualizado a ACTIVO",
                "reactivó al alumno " + nombreCompleto + " (" + alumno.getMatricula() + ")",
                alumno.getMatricula(),
                EstadoRegistro.ACTIVO.name(),
                Map.of("matricula", alumno.getMatricula(), "estado", EstadoRegistro.ACTIVO.name())
        );
    }

    @Override
    @Transactional
    public void eliminar(Long id) {
        Alumno alumno = find(id);
        Persona persona = alumno.getPersona();
        String nombreCompleto = formatNombreAlumno(persona);
        String matricula = alumno.getMatricula() != null ? alumno.getMatricula() : "ALU-#" + alumno.getId();

        List<Inscripcion> inscripciones = inscripcionRepository.findByAlumnoId(id);
        boolean tieneActivas = inscripciones.stream()
                .anyMatch(ins -> ins.getEstado() == EstadoInscripcion.ACTIVA);
        if (tieneActivas) {
            throw new IllegalArgumentException(
                    "No se puede eliminar definitivamente al alumno porque tiene inscripciones activas. Da de baja sus inscripciones primero o utiliza 'Dar de baja'."
            );
        }
        if (!inscripciones.isEmpty() && !pagoRepository.findByInscripcionIn(inscripciones).isEmpty()) {
            throw new IllegalArgumentException(
                    "No se puede eliminar definitivamente al alumno porque cuenta con pagos registrados en su historial. Utiliza 'Dar de baja' para conservar el historial contable."
            );
        }

        if (persona != null) {
            Optional<Usuario> usuarioOpt = usuarioRepository.findByPersonaId(persona.getId());
            if (usuarioOpt.isPresent()) {
                Usuario linkedUser = usuarioOpt.get();
                String currentUsername = getCurrentUsername();
                if (currentUsername != null && currentUsername.equalsIgnoreCase(linkedUser.getNombreUsuario())) {
                    throw new IllegalArgumentException("No puedes eliminar el expediente vinculado a tu propia cuenta en sesión.");
                }
                if (linkedUser.getRol() != null && "SUPER_ADMIN".equalsIgnoreCase(linkedUser.getRol().getNombre())) {
                    throw new IllegalArgumentException("No se puede eliminar un alumno vinculado a una cuenta Super Administrador.");
                }
                usuarioRepository.delete(linkedUser);
            }
        }

        for (Inscripcion ins : inscripciones) {
            List<Asistencia> asistencias = asistenciaRepository.findByInscripcion(ins);
            if (asistencias != null && !asistencias.isEmpty()) {
                asistenciaRepository.deleteAll(asistencias);
            }
        }
        if (!inscripciones.isEmpty()) {
            inscripcionRepository.deleteAll(inscripciones);
        }

        String fotoUrl = persona != null ? persona.getFotoUrl() : null;
        alumnoRepository.delete(alumno);

        if (persona != null && docenteRepository.findByPersonaId(persona.getId()).isEmpty()) {
            personaRepository.delete(persona);
            if (fotoUrl != null && !fotoUrl.isBlank()) {
                try {
                    fileStorageService.eliminarArchivo(fotoUrl);
                } catch (Exception ignored) {
                    // Ignorar si el archivo ya no existe en disco
                }
            }
        }

        bitacoraService.registrarEvento(
                "ALUMNOS",
                "ELIMINACIÓN DE ALUMNO",
                "ELIMINACION",
                id,
                nombreCompleto,
                "Matrícula: " + matricula + " · Registro eliminado definitivamente",
                "eliminó permanentemente al alumno " + nombreCompleto + " (" + matricula + ")",
                matricula,
                "ELIMINADO",
                Map.of("matricula", matricula, "nombreCompleto", nombreCompleto)
        );
    }

    private String getCurrentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        return auth.getName();
    }

    private String formatNombreAlumno(Persona p) {
        if (p == null) return "Alumno";
        return String.format("%s %s %s",
                p.getNombre() != null ? p.getNombre() : "",
                p.getApellidoPaterno() != null ? p.getApellidoPaterno() : "",
                p.getApellidoMaterno() != null ? p.getApellidoMaterno() : "").trim().replaceAll("\\s+", " ");
    }

    @Override
    @Transactional
    public String actualizarFoto(Long id, MultipartFile archivo) {
        Alumno alumno = find(id);
        Persona persona = alumno.getPersona();
        String fotoAnterior = persona.getFotoUrl();
        String nuevaUrl = fileStorageService.guardarFoto(archivo, "alumnos");
        persona.setFotoUrl(nuevaUrl);
        personaRepository.save(persona);

        if (fotoAnterior != null && !fotoAnterior.equals(nuevaUrl)) {
            fileStorageService.eliminarArchivo(fotoAnterior);
        }

        return nuevaUrl;
    }

    private Map<String, Integer> mapHeaders(List<String> headerCells) {
        Map<String, Integer> map = new HashMap<>();
        for (int idx = 0; idx < headerCells.size(); idx++) {
            String key = SpreadsheetUtils.normalizeHeader(headerCells.get(idx));
            switch (key) {
                case "nombres", "nombre" -> map.putIfAbsent("nombres", idx);
                case "apellido_paterno", "paterno", "primer_apellido" -> map.putIfAbsent("apellido_paterno", idx);
                case "apellido_materno", "materno", "segundo_apellido" -> map.putIfAbsent("apellido_materno", idx);
                case "fecha_nacimiento", "nacimiento", "fecha_de_nacimiento" -> map.putIfAbsent("fecha_nacimiento", idx);
                case "curp" -> map.putIfAbsent("curp", idx);
                case "correo", "email", "correo_electronico" -> map.putIfAbsent("correo", idx);
                case "telefono", "celular", "tel" -> map.putIfAbsent("telefono", idx);
                case "direccion", "domicilio" -> map.putIfAbsent("direccion", idx);
                default -> {
                    // Ignorar columnas adicionales desconocidas
                }
            }
        }
        return map;
    }

    private String getCell(List<String> cells, Integer index) {
        if (index == null || index < 0 || index >= cells.size()) {
            return "";
        }
        String value = cells.get(index);
        return value != null ? value.trim() : "";
    }

    private String normalizeCurp(String raw) {
        if (raw == null) return null;
        String cleaned = raw.trim().toUpperCase(Locale.ROOT);
        return cleaned.isEmpty() ? null : cleaned;
    }

    private Alumno find(Long id) {
        return alumnoRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Alumno no encontrado con ID: " + id));
    }

    private String canonicalQrCredential(String matricula) {
        return matricula != null ? matricula.trim().toUpperCase(Locale.ROOT) : "";
    }

    private AlumnoResponse toResponse(Alumno alumno) {
        Persona persona = alumno.getPersona();
        String matricula = alumno.getMatricula();
        return AlumnoResponse.builder()
                .id(alumno.getId())
                .personaId(persona.getId())
                .nombre(persona.getNombre())
                .apellidoPaterno(persona.getApellidoPaterno())
                .apellidoMaterno(persona.getApellidoMaterno())
                .fechaNacimiento(persona.getFechaNacimiento())
                .telefono(persona.getTelefono())
                .direccion(persona.getDireccion())
                .correo(persona.getCorreo())
                .curp(persona.getCurp())
                .fotoUrl(persona.getFotoUrl())
                .matricula(matricula)
                .qrCredential(canonicalQrCredential(matricula))
                .estado(alumno.getEstado() != null ? alumno.getEstado() : EstadoRegistro.ACTIVO)
                .build();
    }
}
