package CasaCulturaAPI.feature.ai.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Configuration
@RequiredArgsConstructor
public class AiLlmClientConfig {

    private final AiLlmProperties properties;

    @Bean(name = "aiLlmRestClient")
    public RestClient aiLlmRestClient() {
        int timeoutSec = Math.max(5, properties.getTimeoutSeconds());
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(Math.min(10, timeoutSec)));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSec));

        String baseUrl = properties.getBaseUrl() != null
                ? properties.getBaseUrl().trim().replaceAll("/+$", "")
                : "http://localhost:11434";

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }
}
