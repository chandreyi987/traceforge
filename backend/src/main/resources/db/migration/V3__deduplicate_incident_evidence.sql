CREATE UNIQUE INDEX uq_incident_evidence_reference
    ON incident_evidence(incident_id, kind, reference_id);
