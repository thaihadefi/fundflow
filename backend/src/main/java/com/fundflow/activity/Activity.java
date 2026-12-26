package com.fundflow.activity;

import com.fundflow.common.WorkflowEvent;
import com.fundflow.common.WorkflowEvent.Subject;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;

/** One line of a timeline: who did what, and when. */
@Entity
public class Activity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private Subject subjectType;
    private UUID subjectId;
    private String action;
    private String note;
    private UUID actorId;
    private Instant createdAt;

    protected Activity() {
        // for JPA
    }

    Activity(WorkflowEvent event) {
        this.subjectType = event.subject();
        this.subjectId = event.subjectId();
        this.action = event.action();
        this.note = event.note();
        this.actorId = event.actorId();
        this.createdAt = Instant.now();
    }
}
