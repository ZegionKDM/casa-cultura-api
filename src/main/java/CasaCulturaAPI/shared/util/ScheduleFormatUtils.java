package CasaCulturaAPI.shared.util;

import CasaCulturaAPI.shared.entity.Docente;
import CasaCulturaAPI.shared.entity.Persona;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public final class ScheduleFormatUtils {

    private static final DateTimeFormatter TIME_HM = DateTimeFormatter.ofPattern("HH:mm");

    private ScheduleFormatUtils() {
    }

    public static String formatDiaEs(DayOfWeek dia) {
        if (dia == null) {
            return "";
        }
        return switch (dia) {
            case MONDAY -> "Lunes";
            case TUESDAY -> "Martes";
            case WEDNESDAY -> "Miércoles";
            case THURSDAY -> "Jueves";
            case FRIDAY -> "Viernes";
            case SATURDAY -> "Sábado";
            case SUNDAY -> "Domingo";
        };
    }

    public static String formatHora(LocalTime hora) {
        if (hora == null) {
            return "";
        }
        return hora.format(TIME_HM);
    }

    public static String formatDocenteNombre(Docente docente) {
        if (docente == null || docente.getPersona() == null) {
            return "Docente";
        }
        Persona p = docente.getPersona();
        String full = String.join(" ",
                p.getNombre() != null ? p.getNombre() : "",
                p.getApellidoPaterno() != null ? p.getApellidoPaterno() : "",
                p.getApellidoMaterno() != null ? p.getApellidoMaterno() : ""
        ).trim().replaceAll("\\s+", " ");
        return full.isBlank() ? "Docente" : full;
    }
}
