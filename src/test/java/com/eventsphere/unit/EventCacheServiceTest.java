package com.eventsphere.unit;

import com.eventsphere.config.CacheNames;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.service.EventCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EventCacheServiceTest {

    @Test
    void evictsImmediatelyWhenNoTransactionIsActive() {
        CacheManager manager = mock(CacheManager.class);
        Cache cache = mock(Cache.class);
        when(manager.getCache(CacheNames.PUBLIC_EVENTS)).thenReturn(cache);
        EventCacheService service = new EventCacheService(mock(EventRepository.class), manager);

        UUID id = UUID.randomUUID();
        service.evictAfterCommit(id);
        service.evictAllAfterCommit();

        verify(cache).evict(id);
        verify(cache).clear();
    }
}
