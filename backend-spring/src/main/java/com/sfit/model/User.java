package com.sfit.model;

import jakarta.persistence.*;

@Entity
@Table(
    name = "users",
    indexes = {
        @Index(name = "idx_users_phone", columnList = "phoneNumber", unique = true)
    }
)
public class User {

    @Id
    @Column(nullable = false, unique = true)
    private String id;

    @Column(nullable = false, unique = true)
    private String phoneNumber;

    private String name;

    @Column(nullable = false)
    private String role = "USER";

    private String createdAt;

    public User() {}

    public User(String id, String phoneNumber, String name, String createdAt) {
        this(id, phoneNumber, name, "USER", createdAt);
    }

    public User(String id, String phoneNumber, String name, String role, String createdAt) {
        this.id = id;
        this.phoneNumber = phoneNumber;
        this.name = name;
        this.role = role != null && !role.isBlank() ? role : "USER";
        this.createdAt = createdAt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String id;
        private String phoneNumber;
        private String name;
        private String role = "USER";
        private String createdAt;

        public Builder id(String id) { this.id = id; return this; }
        public Builder phoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; return this; }
        public Builder name(String name) { this.name = name; return this; }
        public Builder role(String role) { this.role = role; return this; }
        public Builder createdAt(String createdAt) { this.createdAt = createdAt; return this; }
        public User build() { return new User(id, phoneNumber, name, role, createdAt); }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role != null && !role.isBlank() ? role : "USER"; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
