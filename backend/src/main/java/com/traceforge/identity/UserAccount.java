package com.traceforge.identity;
import jakarta.persistence.*; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="users") public class UserAccount { @Id public UUID id=UUID.randomUUID(); @Column(nullable=false,unique=true) public String email; @Column(nullable=false) public String passwordHash; public Instant createdAt=Instant.now(); protected UserAccount(){} public UserAccount(String email,String passwordHash){this.email=email;this.passwordHash=passwordHash;} }
