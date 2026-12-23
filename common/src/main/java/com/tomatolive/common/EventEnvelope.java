package com.tomatolive.common;

import java.time.Instant;
import java.util.UUID;

public record EventEnvelope<T>(UUID eventId, String type, UUID aggregateId,
                               String correlationId, Instant occurredAt, T payload) {}
