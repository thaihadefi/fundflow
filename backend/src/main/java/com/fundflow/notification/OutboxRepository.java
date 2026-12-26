package com.fundflow.notification;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OutboxRepository extends JpaRepository<OutboxMessage, Long> {

    /** SKIP LOCKED: several instances can work at once without picking the same message or waiting for each other. */
    @Query(nativeQuery = true, value = """
            SELECT * FROM outbox_message
            WHERE status = 'PENDING' AND next_attempt_at <= :now
            ORDER BY id LIMIT 1
            FOR UPDATE SKIP LOCKED
            """)
    Optional<OutboxMessage> lockNext(Instant now);
}
