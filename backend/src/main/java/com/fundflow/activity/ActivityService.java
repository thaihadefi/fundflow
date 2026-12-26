package com.fundflow.activity;

import com.fundflow.common.WorkflowEvent;
import com.fundflow.common.WorkflowEvent.Subject;
import java.util.List;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivityService {

    private final ActivityRepository activities;

    public ActivityService(ActivityRepository activities) {
        this.activities = activities;
    }

    /** Runs in the publisher's transaction, so no action can succeed without leaving a trace. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(WorkflowEvent event) {
        activities.save(new Activity(event));
    }

    /** The caller must already have checked that the user may see the subject. */
    @Transactional(readOnly = true)
    public List<ActivityResponse> timeline(Subject subject, UUID subjectId) {
        return activities.findTimeline(subject, subjectId);
    }
}
