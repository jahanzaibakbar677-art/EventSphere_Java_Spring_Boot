package com.eventsphere.dto.audit;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(UUID id, UUID actorId, String actorEmail, String action, String entityType,
                               String entityId, JsonNode metadata, Instant createdAt) {
}
