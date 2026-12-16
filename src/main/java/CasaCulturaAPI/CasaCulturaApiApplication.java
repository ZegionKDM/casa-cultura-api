package CasaCulturaAPI;

import CasaCulturaAPI.config.TimeConfig;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
public class CasaCulturaApiApplication {

	@PostConstruct
	public void configureTimeZone() {
		TimeZone.setDefault(TimeZone.getTimeZone(TimeConfig.MEXICO_CITY_ZONE));
	}

	public static void main(String[] args) {
		TimeZone.setDefault(TimeZone.getTimeZone(TimeConfig.MEXICO_CITY_ZONE));
		SpringApplication.run(CasaCulturaApiApplication.class, args);
	}

}
