CREATE INDEX ix_event_project_service_time
    ON telemetry_events(project_id, service_id, observed_at);

