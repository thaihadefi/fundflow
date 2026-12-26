package com.fundflow.activity;

import com.fundflow.security.Role;
import java.time.Instant;

public record ActivityResponse(Long id, String action, String note, String actorEmail, Role actorRole, Instant createdAt) {
}
