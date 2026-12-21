package com.traceforge.identity;
import com.traceforge.incidents.Severity;
import jakarta.persistence.*; import java.util.UUID;
@Entity @Table(name="alert_rules") public class AlertRule { @Id public UUID id=UUID.randomUUID(); @ManyToOne(optional=false) public Project project; @Column(nullable=false) public String signal; @Column(nullable=false) public double threshold; @Enumerated(EnumType.STRING) @Column(nullable=false) public Severity severity; public boolean enabled=true; protected AlertRule(){} public AlertRule(Project project,String signal,double threshold,Severity severity){this.project=project;this.signal=signal;this.threshold=threshold;this.severity=severity;} }
