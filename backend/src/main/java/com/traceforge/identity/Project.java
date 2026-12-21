package com.traceforge.identity;
import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="projects") public class Project { @Id public UUID id=UUID.randomUUID(); @ManyToOne(optional=false) public Organization organization; @Column(nullable=false) public String name; public String description; public Instant createdAt=Instant.now(); protected Project(){} public Project(Organization organization,String name,String description){this.organization=organization;this.name=name;this.description=description;} }
