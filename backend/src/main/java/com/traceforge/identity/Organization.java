package com.traceforge.identity;
import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="organizations") public class Organization { @Id public UUID id=UUID.randomUUID(); @Column(nullable=false,unique=true) public String name; public Instant createdAt=Instant.now(); protected Organization(){} public Organization(String name){this.name=name;} }
