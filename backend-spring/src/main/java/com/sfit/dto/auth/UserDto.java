package com.sfit.dto.auth;

public class UserDto {
    private String id;
    private String phoneNumber;
    private String username;
    private String name;
    private String role;
    private String createdAt;

    public UserDto() {}

    public UserDto(String id, String phoneNumber, String username, String name, String role, String createdAt) {
        this.id = id;
        this.phoneNumber = phoneNumber;
        this.username = username;
        this.name = name;
        this.role = role;
        this.createdAt = createdAt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String id;
        private String phoneNumber;
        private String username;
        private String name;
        private String role = "USER";
        private String createdAt;

        public Builder id(String id) { this.id = id; return this; }
        public Builder phoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; return this; }
        public Builder username(String username) { this.username = username; return this; }
        public Builder name(String name) { this.name = name; return this; }
        public Builder role(String role) { this.role = role; return this; }
        public Builder createdAt(String createdAt) { this.createdAt = createdAt; return this; }
        public UserDto build() { return new UserDto(id, phoneNumber, username, name, role, createdAt); }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
