package com.traceforge.identity;
import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="services",uniqueConstraints=@UniqueConstraint(columnNames={"project_id","name"})) public class RegisteredService { @Id public UUID id=UUID.randomUUID(); @ManyToOne(optional=false) public Project project; @Column(nullable=false) public String name; public String environment="development"; public Instant createdAt=Instant.now(); protected RegisteredService(){} public RegisteredService(Project project,String name){this.project=project;this.name=name;} }
