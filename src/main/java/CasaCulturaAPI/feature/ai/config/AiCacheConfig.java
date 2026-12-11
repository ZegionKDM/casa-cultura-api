package CasaCulturaAPI.feature.ai.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.support.SimpleCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

@Configuration
@EnableCaching
public class AiCacheConfig {

    public static final String AI_CONVERSATION_MEMORY_CACHE = "aiConversationMemory";
    public static final String AI_MODULE_SUMMARY_CACHE = "aiModuleSummary";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCache conversationMemoryCache = new CaffeineCache(
                AI_CONVERSATION_MEMORY_CACHE,
                Caffeine.newBuilder()
                        .expireAfterAccess(Duration.ofMinutes(20))
                        .maximumSize(500)
                        .build()
        );

        // Caché corta (3 minutos) para resúmenes agregados por módulo en PostgreSQL
        CaffeineCache moduleSummaryCache = new CaffeineCache(
                AI_MODULE_SUMMARY_CACHE,
                Caffeine.newBuilder()
                        .expireAfterWrite(Duration.ofMinutes(3))
                        .maximumSize(200)
                        .build()
        );

        SimpleCacheManager cacheManager = new SimpleCacheManager();
        cacheManager.setCaches(List.of(conversationMemoryCache, moduleSummaryCache));
        return cacheManager;
    }
}
