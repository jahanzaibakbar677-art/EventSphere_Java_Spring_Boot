package com.eventsphere.config;

import com.eventsphere.dto.event.EventCategoryResponse;
import com.eventsphere.dto.event.EventDetailsResponse;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.time.Duration;
import java.util.List;

/**
 * Redis cache configuration. Each cache gets a typed JSON serializer (records are final, so
 * polymorphic default typing is not used). Live ticket inventory is never cached.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    @Bean
    @ConditionalOnProperty(name = "spring.cache.type", havingValue = "redis", matchIfMissing = true)
    public RedisCacheManagerBuilderCustomizer eventSphereCacheCustomizer(ObjectMapper objectMapper) {
        ObjectMapper mapper = objectMapper.copy();
        JavaType categoriesType = mapper.getTypeFactory()
                .constructCollectionType(List.class, EventCategoryResponse.class);
        return builder -> builder
                .cacheDefaults(base(Duration.ofMinutes(10)))
                .withCacheConfiguration(CacheNames.PUBLIC_EVENTS, base(Duration.ofMinutes(10))
                        .serializeValuesWith(pair(new Jackson2JsonRedisSerializer<>(mapper, EventDetailsResponse.class))))
                .withCacheConfiguration(CacheNames.EVENT_CATEGORIES, base(Duration.ofHours(6))
                        .serializeValuesWith(pair(new Jackson2JsonRedisSerializer<Object>(mapper, categoriesType))));
    }

    private static RedisCacheConfiguration base(Duration ttl) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .disableCachingNullValues()
                .prefixCacheNameWith("eventsphere:");
    }

    private static <T> RedisSerializationContext.SerializationPair<T> pair(RedisSerializer<T> serializer) {
        return RedisSerializationContext.SerializationPair.fromSerializer(serializer);
    }
}
