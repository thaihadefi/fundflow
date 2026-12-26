package com.fundflow.activity;

import com.fundflow.common.WorkflowEvent.Subject;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ActivityRepository extends JpaRepository<Activity, Long> {

    @Query("""
            SELECT new com.fundflow.activity.ActivityResponse(a.id, a.action, a.note, u.email, u.role, a.createdAt)
            FROM Activity a JOIN AppUser u ON u.id = a.actorId
            WHERE a.subjectType = :subject AND a.subjectId = :subjectId
            ORDER BY a.id
            """)
    List<ActivityResponse> findTimeline(Subject subject, UUID subjectId);
}
