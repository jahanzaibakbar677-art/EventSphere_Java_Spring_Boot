package com.eventsphere.service;

import com.eventsphere.config.CacheNames;
import com.eventsphere.dto.event.EventCategoryResponse;
import com.eventsphere.mapper.EventMapper;
import com.eventsphere.repository.EventCategoryRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class EventCategoryService {

    private final EventCategoryRepository repository;

    public EventCategoryService(EventCategoryRepository repository) {
        this.repository = repository;
    }

    @Cacheable(cacheNames = CacheNames.EVENT_CATEGORIES, key = "'all'")
    @Transactional(readOnly = true)
    public List<EventCategoryResponse> listAll() {
        return repository.findAllByOrderByNameAsc().stream().map(EventMapper::toCategory).toList();
    }
}
