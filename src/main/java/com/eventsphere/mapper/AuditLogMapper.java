package com.eventsphere.mapper;

import com.eventsphere.dto.audit.AuditLogResponse;
import com.eventsphere.entity.AuditLog;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

@Component
public class AuditLogMapper {

    private final ObjectMapper objectMapper;

    public AuditLogMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public AuditLogResponse toResponse(AuditLog log) {
        JsonNode metadata = null;
        if (log.getMetadata() != null) {
            try {
                metadata = objectMapper.readTree(log.getMetadata());
            } catch (JsonProcessingException e) {
                metadata = null;
            }
        }
        return new AuditLogResponse(log.getId(), log.getActorId(), log.getActorEmail(), log.getAction(),
                log.getEntityType(), log.getEntityId(), metadata, log.getCreatedAt());
    }
}
