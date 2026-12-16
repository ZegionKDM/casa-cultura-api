package CasaCulturaAPI.config;

import CasaCulturaAPI.feature.asistencias.service.AsistenciaService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

@Component
@RequiredArgsConstructor
public class AttendanceScheduler {
    private final AsistenciaService asistenciaService;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${attendance.absence-check-ms:60000}")
    public void generateAbsences() {
        LocalDate hoyMexico = LocalDate.ofInstant(clock.instant(), TimeConfig.MEXICO_CITY_ZONE);
        asistenciaService.generarFaltas(hoyMexico);
    }
}
