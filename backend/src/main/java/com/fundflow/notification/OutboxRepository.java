package com.fundflow.notification;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OutboxRepository extends JpaRepository<OutboxMessage, Long> {

    /** The longest-due message goes first so old failures cannot hold back new e-mails.
     * SKIP LOCKED lets several instances work at once without picking the same message or waiting for each other.
     */
    @Query(nativeQuery = true, value = """
            SELECT * FROM outbox_message
            WHERE status = 'PENDING' AND next_attempt_at <= :now
            ORDER BY next_attempt_at, id LIMIT 1
            FOR UPDATE SKIP LOCKED
            """)
    Optional<OutboxMessage> lockNext(Instant now);
}
