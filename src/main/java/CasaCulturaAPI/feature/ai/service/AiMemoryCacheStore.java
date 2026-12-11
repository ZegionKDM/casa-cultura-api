package CasaCulturaAPI.feature.ai.service;

import CasaCulturaAPI.feature.ai.config.AiCacheConfig;
import CasaCulturaAPI.feature.ai.domain.AiConversationState;
import CasaCulturaAPI.feature.ai.domain.AiUserRole;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

@Component
public class AiMemoryCacheStore {

    @Cacheable(
            cacheNames = AiCacheConfig.AI_CONVERSATION_MEMORY_CACHE,
            key = "#userId + ':' + #role.name()"
    )
    public AiConversationState get(Long userId, AiUserRole role) {
        return AiConversationState.empty();
    }

    @CachePut(
            cacheNames = AiCacheConfig.AI_CONVERSATION_MEMORY_CACHE,
            key = "#userId + ':' + #role.name()"
    )
    public AiConversationState put(Long userId, AiUserRole role, AiConversationState state) {
        return state != null ? state : AiConversationState.empty();
    }

    @CacheEvict(
            cacheNames = AiCacheConfig.AI_CONVERSATION_MEMORY_CACHE,
            key = "#userId + ':' + #role.name()"
    )
    public void evict(Long userId, AiUserRole role) {
        // Spring Cache elimina la entrada de memoria conversacional para (userId + role)
    }
}
