package CasaCulturaAPI.feature.notificaciones.service;

import CasaCulturaAPI.feature.alumnos.repository.AlumnoRepository;
import CasaCulturaAPI.feature.docentes.repository.DocenteRepository;
import CasaCulturaAPI.feature.inscripciones.repository.InscripcionRepository;
import CasaCulturaAPI.feature.notificaciones.dto.NotificacionDto;
import CasaCulturaAPI.feature.notificaciones.entity.NotificacionLiberada;
import CasaCulturaAPI.feature.notificaciones.repository.NotificacionLiberadaRepository;
import CasaCulturaAPI.feature.pagos.repository.PagoRepository;
import CasaCulturaAPI.shared.entity.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificacionServiceImpl implements NotificacionService {

    private final NotificacionLiberadaRepository notificacionLiberadaRepository;
    private final PagoRepository pagoRepository;
    private final AlumnoRepository alumnoRepository;
    private final DocenteRepository docenteRepository;
    private final InscripcionRepository inscripcionRepository;

    @Override
    @Transactional(readOnly = true)
    public List<NotificacionDto> obtenerNotificacionesActivas() {
        List<NotificacionLiberada> todasLiberadas = notificacionLiberadaRepository.findAll();
        Set<String> clavesLiberadas = todasLiberadas.stream()
                .map(NotificacionLiberada::getClave)
                .collect(Collectors.toSet());

        LocalDateTime limiteLiberacionTemporal = LocalDateTime.now().minusHours(24);
        Set<String> clavesLiberadasRecientes = todasLiberadas.stream()
                .filter(nl -> nl.getFechaLiberacion() != null && nl.getFechaLiberacion().isAfter(limiteLiberacionTemporal))
                .map(NotificacionLiberada::getClave)
                .collect(Collectors.toSet());

        List<NotificacionDto> resultado = new ArrayList<>();
        LocalDate hoy = LocalDate.now();

        // 1. Pagos en base de datos (PENDIENTE o VENCIDO)
        List<Pago> pagosFaltantes = pagoRepository.findPagosConDetallePorEstados(
                List.of(EstadoPago.PENDIENTE, EstadoPago.VENCIDO)
        );

        Set<Long> inscripcionesConPagoIdentificado = new HashSet<>();

        for (Pago pago : pagosFaltantes) {
            if (pago.getInscripcion() != null) {
                inscripcionesConPagoIdentificado.add(pago.getInscripcion().getId());
            }

            boolean isVencido = pago.getEstado() == EstadoPago.VENCIDO ||
                    (pago.getFechaVencimiento() != null && pago.getFechaVencimiento().isBefore(hoy));
            boolean isProximoVencer = !isVencido && pago.getFechaVencimiento() != null &&
                    !pago.getFechaVencimiento().isAfter(hoy.plusDays(7));

            String clave;
            String tipo;
            String severidad;
            String titulo;

            if (isVencido) {
                clave = "pago-retrasado-" + pago.getId();
                tipo = "PAGO_RETRASADO";
                severidad = "danger";
                titulo = "Pago retrasado / vencido";
            } else if (isProximoVencer) {
                clave = "pago-proximo-vencer-" + pago.getId();
                tipo = "PAGO_PROXIMO_VENCER";
                severidad = "warning";
                titulo = "Pago próximo a vencer (1 semana)";
            } else {
                clave = "pago-faltante-" + pago.getId();
                tipo = "PAGO_FALTANTE";
                severidad = "warning";
                titulo = "Pago pendiente de cobro";
            }

            if (clavesLiberadas.contains(clave) || clavesLiberadas.contains("pago-faltante-" + pago.getId())) {
                continue;
            }

            String alumnoNombre = "Alumno";
            String matricula = "S/M";
            if (pago.getInscripcion() != null && pago.getInscripcion().getAlumno() != null) {
                Alumno al = pago.getInscripcion().getAlumno();
                matricula = al.getMatricula() != null ? al.getMatricula() : "S/M";
                if (al.getPersona() != null) {
                    alumnoNombre = (al.getPersona().getNombre() + " " + al.getPersona().getApellidoPaterno()).trim();
                }
            }

            String taller = (pago.getInscripcion() != null && pago.getInscripcion().getGrupo() != null)
                    ? pago.getInscripcion().getGrupo().getNombreGrupo()
                    : (pago.getPeriodo() != null ? pago.getPeriodo() : "Taller");

            double monto = pago.getMonto() != null ? pago.getMonto() : 0.0;
            String fechaVenc = pago.getFechaVencimiento() != null ? pago.getFechaVencimiento().toString() : "Sin fecha";

            String detalle;
            if (isVencido) {
                detalle = String.format("El alumno %s (%s) adeuda un pago retrasado de $%.2f en %s. Venció el %s.",
                        alumnoNombre, matricula, monto, taller, fechaVenc);
            } else if (isProximoVencer) {
                detalle = String.format("El alumno %s (%s) tiene un pago de $%.2f en %s próximo a vencer el %s (plazo de 1 semana).",
                        alumnoNombre, matricula, monto, taller, fechaVenc);
            } else {
                detalle = String.format("%s (%s) adeuda $%.2f en %s. Vencimiento: %s.",
                        alumnoNombre, matricula, monto, taller, fechaVenc);
            }

            resultado.add(NotificacionDto.builder()
                    .id(clave)
                    .tipo(tipo)
                    .titulo(titulo)
                    .detalle(detalle)
                    .fecha(pago.getFechaVencimiento() != null ? pago.getFechaVencimiento().toString() : hoy.toString())
                    .severidad(severidad)
                    .ruta("/admin/pagos")
                    .liberable(true)
                    .metadata(Map.of(
                            "pagoId", pago.getId(),
                            "alumno", alumnoNombre,
                            "matricula", matricula,
                            "monto", monto,
                            "estado", pago.getEstado().name()
                    ))
                    .build());
        }

        // 2. Inscripciones activas que aún no cuentan con pago de inscripción registrado
        List<Inscripcion> inscripcionesActivas = inscripcionRepository.findInscripcionesActivasConDetalle(EstadoInscripcion.ACTIVA);
        List<Pago> todosLosPagos = pagoRepository.findAll();

        for (Inscripcion inscripcion : inscripcionesActivas) {
            // Verificar si ya tiene pago de inscripción cubierto
            boolean tieneInscripcionPagada = todosLosPagos.stream()
                    .anyMatch(p -> p.getInscripcion() != null
                            && p.getInscripcion().getId().equals(inscripcion.getId())
                            && p.getTipoPago() == TipoPago.INSCRIPCION
                            && p.getEstado() == EstadoPago.PAGADO);

            if (!tieneInscripcionPagada) {
                // Verificar si ya se procesó en el bloque 1 como pago pendiente
                boolean yaProcesadaEnPagos = inscripcionesConPagoIdentificado.contains(inscripcion.getId());
                if (yaProcesadaEnPagos) {
                    continue;
                }

                LocalDate fechaInsc = inscripcion.getFechaInscripcion() != null ? inscripcion.getFechaInscripcion() : hoy;
                LocalDate fechaLimite = fechaInsc.plusDays(7);
                boolean isVencida = hoy.isAfter(fechaLimite);

                String clave = isVencida ? ("inscripcion-retrasada-" + inscripcion.getId()) : ("inscripcion-pendiente-" + inscripcion.getId());
                if (clavesLiberadas.contains(clave)) {
                    continue;
                }

                String alumnoNombre = "Alumno";
                String matricula = "S/M";
                if (inscripcion.getAlumno() != null) {
                    matricula = inscripcion.getAlumno().getMatricula() != null ? inscripcion.getAlumno().getMatricula() : "S/M";
                    if (inscripcion.getAlumno().getPersona() != null) {
                        Persona per = inscripcion.getAlumno().getPersona();
                        alumnoNombre = (per.getNombre() + " " + per.getApellidoPaterno()).trim();
                    }
                }

                String taller = (inscripcion.getGrupo() != null)
                        ? inscripcion.getGrupo().getNombreGrupo()
                        : "Taller Cultural";

                String severidad = isVencida ? "danger" : "warning";
                String tipo = isVencida ? "PAGO_RETRASADO" : "PAGO_INSCRIPCION_PENDIENTE";
                String titulo = isVencida ? "Inscripción vencida / pago retrasado" : "Pago pendiente de inscripción";

                String detalle = String.format("El alumno %s (%s) tiene pendiente la cuota de inscripción ($500.00) en el taller %s.%s",
                        alumnoNombre,
                        matricula,
                        taller,
                        isVencida ? " (Plazo de 1 semana vencido el " + fechaLimite + ")" : " (Límite: " + fechaLimite + ")");

                resultado.add(NotificacionDto.builder()
                        .id(clave)
                        .tipo(tipo)
                        .titulo(titulo)
                        .detalle(detalle)
                        .fecha(fechaLimite.toString())
                        .severidad(severidad)
                        .ruta("/admin/pagos")
                        .liberable(true)
                        .metadata(Map.of(
                                "inscripcionId", inscripcion.getId(),
                                "alumno", alumnoNombre,
                                "matricula", matricula,
                                "monto", 500.0,
                                "estado", isVencida ? "VENCIDO" : "PENDIENTE"
                        ))
                        .build());
            }
        }

        // 3. Alumnos sin usuarios creados
        List<Alumno> alumnosSinUsuario = alumnoRepository.findAlumnosSinUsuarioConPersona(EstadoRegistro.ACTIVO);
        for (Alumno alumno : alumnosSinUsuario) {
            String clave = "alumno-sin-usuario-" + alumno.getId();
            if (clavesLiberadasRecientes.contains(clave)) {
                continue;
            }

            String alumnoNombre = alumno.getPersona() != null
                    ? (alumno.getPersona().getNombre() + " " + alumno.getPersona().getApellidoPaterno()).trim()
                    : "Alumno";
            String matricula = alumno.getMatricula() != null ? alumno.getMatricula() : "S/M";

            String detalle = String.format("El alumno %s (%s) no cuenta con credenciales de usuario registradas para acceder al portal.",
                    alumnoNombre, matricula);

            resultado.add(NotificacionDto.builder()
                    .id(clave)
                    .tipo("ALUMNO_SIN_USUARIO")
                    .titulo("Alumno sin usuario de acceso")
                    .detalle(detalle)
                    .fecha(alumno.getCreatedAt() != null ? alumno.getCreatedAt().toLocalDate().toString() : hoy.toString())
                    .severidad("warning")
                    .ruta("/admin/usuarios")
                    .liberable(true)
                    .metadata(Map.of(
                            "alumnoId", alumno.getId(),
                            "matricula", matricula,
                            "nombre", alumnoNombre
                    ))
                    .build());
        }

        // 4. Docentes sin usuarios creados
        List<Docente> docentesSinUsuario = docenteRepository.findDocentesSinUsuarioConPersona(EstadoRegistro.ACTIVO);
        for (Docente docente : docentesSinUsuario) {
            String clave = "docente-sin-usuario-" + docente.getId();
            if (clavesLiberadasRecientes.contains(clave)) {
                continue;
            }

            String docenteNombre = docente.getPersona() != null
                    ? (docente.getPersona().getNombre() + " " + docente.getPersona().getApellidoPaterno()).trim()
                    : "Docente";
            String codigo = docente.getCodigo() != null ? docente.getCodigo() : "S/C";
            String especialidad = docente.getEspecialidad() != null ? docente.getEspecialidad() : "General";

            String detalle = String.format("El docente %s (%s - %s) no cuenta con credenciales de usuario registradas para acceder al portal.",
                    docenteNombre, codigo, especialidad);

            resultado.add(NotificacionDto.builder()
                    .id(clave)
                    .tipo("DOCENTE_SIN_USUARIO")
                    .titulo("Docente sin usuario de acceso")
                    .detalle(detalle)
                    .fecha(docente.getCreatedAt() != null ? docente.getCreatedAt().toLocalDate().toString() : hoy.toString())
                    .severidad("warning")
                    .ruta("/admin/usuarios")
                    .liberable(true)
                    .metadata(Map.of(
                            "docenteId", docente.getId(),
                            "codigo", codigo,
                            "nombre", docenteNombre,
                            "especialidad", especialidad
                    ))
                    .build());
        }

        // 5. Notificación mensual de los apartados de monetización, reportes y gráficas
        YearMonth mesActual = YearMonth.now();
        String claveMensual = "mensual-monetizacion-" + mesActual;
        if (!clavesLiberadas.contains(claveMensual)) {
            String nombreMes = mesActual.getMonth().getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es-MX"));
            if (nombreMes != null && !nombreMes.isEmpty()) {
                nombreMes = nombreMes.substring(0, 1).toUpperCase() + nombreMes.substring(1);
            }

            String titulo = "Resumen mensual: Monetización, Reportes y Gráficas";
            String detalle = String.format("Métricas de %s %d listas para revisión: Consulta los balances de recaudación, reportes y gráficas de rendimiento.",
                    nombreMes, mesActual.getYear());

            resultado.add(NotificacionDto.builder()
                    .id(claveMensual)
                    .tipo("MENSUAL_MONETIZACION")
                    .titulo(titulo)
                    .detalle(detalle)
                    .fecha(hoy.toString())
                    .severidad("info")
                    .ruta("/admin/monetizacion")
                    .liberable(true)
                    .metadata(Map.of(
                            "periodo", mesActual.toString(),
                            "mes", nombreMes != null ? nombreMes : "",
                            "anio", mesActual.getYear()
                    ))
                    .build());
        }

        return resultado;
    }

    @Override
    @Transactional
    public void liberarNotificacion(String clave, Long usuarioId) {
        if (!notificacionLiberadaRepository.existsByClave(clave)) {
            NotificacionLiberada notif = NotificacionLiberada.builder()
                    .clave(clave)
                    .usuarioId(usuarioId)
                    .fechaLiberacion(LocalDateTime.now())
                    .build();
            notificacionLiberadaRepository.save(notif);
            log.info("Notificación con clave '{}' liberada por usuario ID {}", clave, usuarioId);
        }
    }

    @Override
    @Transactional
    public void liberarTodas(Long usuarioId) {
        List<NotificacionDto> activas = obtenerNotificacionesActivas();
        LocalDateTime ahora = LocalDateTime.now();
        for (NotificacionDto notif : activas) {
            if (!notificacionLiberadaRepository.existsByClave(notif.getId())) {
                NotificacionLiberada entidad = NotificacionLiberada.builder()
                        .clave(notif.getId())
                        .usuarioId(usuarioId)
                        .fechaLiberacion(ahora)
                        .build();
                notificacionLiberadaRepository.save(entidad);
            }
        }
        log.info("Todas las notificaciones activas ({}) fueron liberadas por usuario ID {}", activas.size(), usuarioId);
    }
}
