package com.sfit.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class LoginRequest {

    @NotBlank(message = "Username is required.")
    @Size(max = 254, message = "Username or email is too long.")
    private String username;

    @NotBlank(message = "Password is required.")
    @Size(max = 72, message = "Password is too long.")
    private String password;

    public LoginRequest() {
    }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
