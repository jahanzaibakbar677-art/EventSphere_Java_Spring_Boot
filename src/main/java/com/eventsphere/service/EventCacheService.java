package com.eventsphere.service;

import com.eventsphere.config.CacheNames;
import com.eventsphere.dto.event.EventDetailsResponse;
import com.eventsphere.entity.Event;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.EventMapper;
import com.eventsphere.repository.EventRepository;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * Read-through cache for the static part of published events. Inventory is never cached. Eviction
 * happens after the writing transaction commits so a concurrent reader cannot re-cache stale data
 * from before the change.
 */
@Service
public class EventCacheService {

    private final EventRepository eventRepository;
    private final CacheManager cacheManager;

    public EventCacheService(EventRepository eventRepository, CacheManager cacheManager) {
        this.eventRepository = eventRepository;
        this.cacheManager = cacheManager;
    }

    @Cacheable(cacheNames = CacheNames.PUBLIC_EVENTS, key = "#eventId")
    @Transactional(readOnly = true)
    public EventDetailsResponse getPublishedDetails(UUID eventId) {
        Event event = eventRepository.findDetailedById(eventId)
                .filter(Event::isPubliclyVisible)
                .orElseThrow(() -> new NotFoundException("Event", eventId));
        return EventMapper.toDetails(event);
    }

    public void evictAfterCommit(UUID eventId) {
        afterCommit(() -> {
            Cache cache = cacheManager.getCache(CacheNames.PUBLIC_EVENTS);
            if (cache != null) {
                cache.evict(eventId);
            }
        });
    }

    public void evictAllAfterCommit() {
        afterCommit(() -> {
            Cache cache = cacheManager.getCache(CacheNames.PUBLIC_EVENTS);
            if (cache != null) {
                cache.clear();
            }
        });
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
