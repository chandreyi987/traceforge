package com.traceforge.identity;
import jakarta.persistence.*; import java.util.UUID;
@Entity @Table(name="endpoints") public class Endpoint { @Id public UUID id=UUID.randomUUID(); @ManyToOne(optional=false) public RegisteredService service; @Column(nullable=false) public String method,path; protected Endpoint(){} public Endpoint(RegisteredService service,String method,String path){this.service=service;this.method=method;this.path=path;} }
