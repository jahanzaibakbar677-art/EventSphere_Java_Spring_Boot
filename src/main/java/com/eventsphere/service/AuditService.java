package com.eventsphere.service;

import com.eventsphere.dto.audit.AuditLogResponse;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.entity.AuditLog;
import com.eventsphere.mapper.AuditLogMapper;
import com.eventsphere.repository.AuditLogRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.security.CurrentUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Writes audit entries in the caller's transaction, so an audit row exists if and only if the
 * audited change was committed. Callers must never put secrets in metadata.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository repository;
    private final AuditLogMapper mapper;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository repository, AuditLogMapper mapper, ObjectMapper objectMapper) {
        this.repository = repository;
        this.mapper = mapper;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(String action, String entityType, Object entityId, Object... keyValues) {
        AppUserPrincipal actor = CurrentUser.get().orElse(null);
        recordAs(actor != null ? actor.getId() : null, actor != null ? actor.getUsername() : null,
                action, entityType, entityId, keyValues);
    }

    @Transactional
    public void recordAs(UUID actorId, String actorEmail, String action, String entityType, Object entityId,
                         Object... keyValues) {
        repository.save(new AuditLog(actorId, actorEmail, action, entityType,
                entityId != null ? entityId.toString() : null, toJson(keyValues)));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(String entityType, String entityId, String action, UUID actorId,
                                                 Instant from, Instant to, Pageable pageable) {
        Specification<AuditLog> spec = (root, query, cb) -> cb.conjunction();
        if (entityType != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("entityType"), entityType));
        }
        if (entityId != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("entityId"), entityId));
        }
        if (action != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("action"), action));
        }
        if (actorId != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("actorId"), actorId));
        }
        if (from != null) {
            spec = spec.and((r, q, cb) -> cb.greaterThanOrEqualTo(r.get("createdAt"), from));
        }
        if (to != null) {
            spec = spec.and((r, q, cb) -> cb.lessThan(r.get("createdAt"), to));
        }
        return PageResponse.of(repository.findAll(spec, pageable), mapper::toResponse);
    }

    private String toJson(Object... keyValues) {
        if (keyValues == null || keyValues.length == 0) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            Object value = keyValues[i + 1];
            map.put(String.valueOf(keyValues[i]), value instanceof Enum<?> e ? e.name() : value);
        }
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            log.warn("Could not serialise audit metadata", e);
            return null;
        }
    }
}
