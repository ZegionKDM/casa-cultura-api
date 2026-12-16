package CasaCulturaAPI.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class TimeConfig {

    public static final ZoneId MEXICO_CITY_ZONE = ZoneId.of("America/Mexico_City");

    @Bean
    public Clock appClock() {
        return Clock.system(MEXICO_CITY_ZONE);
    }
}
