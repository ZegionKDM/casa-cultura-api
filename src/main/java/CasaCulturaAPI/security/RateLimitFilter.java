package CasaCulturaAPI.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String RATE_LIMIT_BODY =
            "{\"success\":false,\"message\":\"Demasiadas solicitudes. Límite de peticiones excedido, intenta nuevamente en un minuto.\",\"data\":{\"error\":\"TOO_MANY_REQUESTS\",\"retryAfterSeconds\":60}}";

    private final JwtService jwtService;
    private final boolean enabled;
    private final int loginPerMinute;
    private final int aiPerMinute;
    private final int apiPerMinute;

    private final Cache<String, AtomicInteger> buckets = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1))
            .maximumSize(10_000)
            .build();

    public RateLimitFilter(
            JwtService jwtService,
            @Value("${security.rate-limit.enabled:true}") boolean enabled,
            @Value("${security.rate-limit.login-per-minute:10}") int loginPerMinute,
            @Value("${security.rate-limit.ai-per-minute:15}") int aiPerMinute,
            @Value("${security.rate-limit.api-per-minute:120}") int apiPerMinute) {
        this.jwtService = jwtService;
        this.enabled = enabled;
        this.loginPerMinute = loginPerMinute;
        this.aiPerMinute = aiPerMinute;
        this.apiPerMinute = apiPerMinute;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        String uri = request.getRequestURI();
        if (uri == null || !uri.startsWith("/api/") || "/api/v1/events/stream".equals(uri)) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = resolveClientIp(request);
        String bucketKey;
        int limit;

        if (isLoginPath(uri)) {
            bucketKey = "login:" + clientIp;
            limit = loginPerMinute;
        } else if (uri.startsWith("/api/ai/")) {
            String actor = resolveAiActor(request, clientIp);
            bucketKey = "ai:" + actor;
            limit = aiPerMinute;
        } else {
            String actor = resolveAiActor(request, clientIp);
            bucketKey = "api:" + actor;
            limit = apiPerMinute;
        }

        AtomicInteger counter = buckets.get(bucketKey, k -> new AtomicInteger(0));
        int currentCount = counter.incrementAndGet();

        if (currentCount > limit) {
            log.warn("Rate limit excedido para clave={} uri={} intentos={}/{}", bucketKey, uri, currentCount, limit);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Retry-After", "60");
            response.getWriter().write(RATE_LIMIT_BODY);
            return;
        }

        filterChain.doFilter(request, response);
    }

    public void clearBuckets() {
        buckets.invalidateAll();
    }

    private boolean isLoginPath(String uri) {
        return "/api/auth/login".equals(uri) || "/api/v1/auth/login".equals(uri);
    }

    private String resolveAiActor(HttpServletRequest request, String clientIp) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String username = jwtService.extractUsername(header.substring(7));
                if (username != null && !username.isBlank()) {
                    return "user:" + username + "|ip:" + clientIp;
                }
            } catch (Exception ignored) {
                // Fallback a IP si el token es inválido o expirado
            }
        }
        return "ip:" + clientIp;
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        String remoteAddr = request.getRemoteAddr();
        return (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr : "unknown";
    }
}
