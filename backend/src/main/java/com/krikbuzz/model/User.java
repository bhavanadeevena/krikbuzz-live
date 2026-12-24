package com.krikbuzz.model;
import jakarta.persistence.*;
@Entity @Table(name="users")
public class User {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(unique=true,nullable=false) public String email;
 @Column(nullable=false) public String password;
 @Column(nullable=false) public String name;
 @Enumerated(EnumType.STRING) public Role role=Role.FAN;
 public enum Role { FAN, ADMIN }
 public User() {}
}
