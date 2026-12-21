package com.traceforge.incidents;
import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="incident_events") public class IncidentEvent { @Id public UUID id=UUID.randomUUID(); public UUID incidentId,actorId; public String eventType,details; public Instant occurredAt=Instant.now(); protected IncidentEvent(){} public IncidentEvent(UUID incidentId,UUID actorId,String eventType,String details){this.incidentId=incidentId;this.actorId=actorId;this.eventType=eventType;this.details=details;} }
