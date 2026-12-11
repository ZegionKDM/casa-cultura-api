package CasaCulturaAPI.shared.util;

import CasaCulturaAPI.shared.entity.Grupo;
import CasaCulturaAPI.shared.entity.Inscripcion;
import CasaCulturaAPI.shared.entity.OfertaCurso;
import CasaCulturaAPI.shared.entity.Pago;
import CasaCulturaAPI.shared.entity.TipoPago;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

public final class WorkshopBillingUtils {

    public static final boolean DEFAULT_COBRA_INSCRIPCION = true;
    public static final BigDecimal DEFAULT_COSTO_INSCRIPCION = new BigDecimal("300.00");
    public static final BigDecimal DEFAULT_COSTO_MENSUALIDAD = new BigDecimal("200.00");
    public static final double DEFAULT_COSTO_RECARGO = 150.0;

    private WorkshopBillingUtils() {
    }

    public static OfertaCurso extractOferta(Inscripcion inscripcion) {
        if (inscripcion == null || inscripcion.getGrupo() == null) {
            return null;
        }
        return inscripcion.getGrupo().getOferta();
    }

    public static boolean esCursoVerano(Inscripcion inscripcion) {
        if (inscripcion == null || inscripcion.getGrupo() == null) {
            return false;
        }
        Grupo g = inscripcion.getGrupo();
        String grupoNombre = g.getNombreGrupo() != null ? g.getNombreGrupo().toLowerCase() : "";
        String ofertaTipo = (g.getOferta() != null && g.getOferta().getTipo() != null)
                ? g.getOferta().getTipo().toLowerCase() : "";
        String cursoNombre = (g.getOferta() != null && g.getOferta().getCurso() != null && g.getOferta().getCurso().getNombre() != null)
                ? g.getOferta().getCurso().getNombre().toLowerCase() : "";
        return grupoNombre.contains("verano") || ofertaTipo.contains("verano") || cursoNombre.contains("verano");
    }

    public static boolean cobraInscripcion(OfertaCurso oferta) {
        if (oferta == null || oferta.getCobraInscripcion() == null) {
            return DEFAULT_COBRA_INSCRIPCION;
        }
        return oferta.getCobraInscripcion();
    }

    public static BigDecimal costoInscripcionDecimal(OfertaCurso oferta) {
        if (!cobraInscripcion(oferta)) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (oferta == null || oferta.getCostoInscripcion() == null) {
            return DEFAULT_COSTO_INSCRIPCION;
        }
        return oferta.getCostoInscripcion().setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal costoMensualidadDecimal(OfertaCurso oferta) {
        if (oferta == null || oferta.getCostoMensualidad() == null) {
            return DEFAULT_COSTO_MENSUALIDAD;
        }
        return oferta.getCostoMensualidad().setScale(2, RoundingMode.HALF_UP);
    }

    public static double costoInscripcion(OfertaCurso oferta) {
        return costoInscripcionDecimal(oferta).doubleValue();
    }

    public static double costoMensualidad(OfertaCurso oferta) {
        return costoMensualidadDecimal(oferta).doubleValue();
    }

    public static double resolveDefaultMonto(TipoPago tipoPago, OfertaCurso oferta) {
        if (tipoPago == null) {
            return 0.0;
        }
        return switch (tipoPago) {
            case INSCRIPCION -> costoInscripcion(oferta);
            case MENSUALIDAD -> costoMensualidad(oferta);
            case RECARGO -> DEFAULT_COSTO_RECARGO;
            case CURSO_VERANO -> 0.0;
        };
    }

    public static double resolveMonto(Pago pago) {
        if (pago == null) {
            return 0.0;
        }
        if (pago.getMonto() != null) {
            return pago.getMonto();
        }
        return resolveDefaultMonto(pago.getTipoPago(), extractOferta(pago.getInscripcion()));
    }

    /**
     * Calcula los meses inclusivos del ciclo entre fechaInicio y fechaFin.
     * Ej. 2026-01-01 a 2026-06-30 => 6 meses.
     */
    public static int calcularMesesTotales(LocalDate fechaInicio, LocalDate fechaFin) {
        if (fechaInicio == null || fechaFin == null) {
            return 6;
        }
        int months = (fechaFin.getYear() - fechaInicio.getYear()) * 12
                + (fechaFin.getMonthValue() - fechaInicio.getMonthValue()) + 1;
        return Math.max(1, months);
    }

    /**
     * Calcula el total de mensualidades del ciclo según si cobra inscripción o no.
     * - Si cobra inscripción: mesesTotales - 1 (el primer mes corresponde a la inscripción).
     * - Si NO cobra inscripción: mesesTotales.
     */
    public static int calcularTotalMensualidades(OfertaCurso oferta) {
        int totalMonths = oferta != null
                ? calcularMesesTotales(oferta.getFechaInicio(), oferta.getFechaFin())
                : 6;
        return cobraInscripcion(oferta) ? Math.max(0, totalMonths - 1) : totalMonths;
    }

    public static int calcularMensualidadesTranscurridas(Inscripcion inscripcion, LocalDate referencia) {
        LocalDate hoy = referencia != null ? referencia : LocalDate.now();
        OfertaCurso oferta = extractOferta(inscripcion);
        LocalDate startDate = obtenerFechaInicio(inscripcion);
        int totalMonths = oferta != null
                ? calcularMesesTotales(oferta.getFechaInicio(), oferta.getFechaFin())
                : 6;
        int totalMensualidades = calcularTotalMensualidades(oferta);

        int elapsedMonths = 0;
        if (!hoy.isBefore(startDate)) {
            elapsedMonths = Math.min(
                    totalMonths,
                    (hoy.getYear() - startDate.getYear()) * 12 + (hoy.getMonthValue() - startDate.getMonthValue()) + 1
            );
        }
        if (cobraInscripcion(oferta)) {
            return Math.min(totalMensualidades, Math.max(0, elapsedMonths - 1));
        }
        return Math.min(totalMensualidades, elapsedMonths);
    }

    public static LocalDate obtenerFechaInicio(Inscripcion inscripcion) {
        OfertaCurso oferta = extractOferta(inscripcion);
        if (oferta != null && oferta.getFechaInicio() != null) {
            return oferta.getFechaInicio();
        }
        if (inscripcion != null && inscripcion.getFechaInscripcion() != null) {
            return inscripcion.getFechaInscripcion();
        }
        return LocalDate.now();
    }

    public static LocalDate calcularSiguienteVencimientoMensualidad(Inscripcion inscripcion, long mensualidadesPagadas) {
        OfertaCurso oferta = extractOferta(inscripcion);
        LocalDate startDate = obtenerFechaInicio(inscripcion);
        long offset = (cobraInscripcion(oferta) ? 1L : 0L) + Math.max(0L, mensualidadesPagadas);
        return startDate.plusMonths(offset).withDayOfMonth(1);
    }
}
