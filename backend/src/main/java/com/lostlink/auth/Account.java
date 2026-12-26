package com.lostlink.auth;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "users")
class Account {
    @Id UUID id;
    String email;
    String displayName;
    String passwordHash;
    boolean verified;
    boolean suspended;
    boolean emailAlerts;
    @Version long version;
    Instant updatedAt;

    @ElementCollection
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role")
    Set<String> roles = new HashSet<>();

    @PreUpdate
    void touch() { updatedAt = Instant.now(); }

    Profile profile() {
        return new Profile(id, email, displayName, emailAlerts, Set.copyOf(roles));
    }

    record Profile(UUID id, String email, String displayName, boolean emailAlerts, Set<String> roles) {}
}
