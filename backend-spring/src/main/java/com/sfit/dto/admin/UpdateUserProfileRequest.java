package com.sfit.dto.admin;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class UpdateUserProfileRequest {

    @NotBlank(message = "Username is required.")
    @Pattern(regexp = "^[A-Za-z0-9_-]{3,32}$", message = "Username must be 3-32 letters, numbers, underscores, or hyphens.")
    private String username;

    @NotBlank(message = "Display name is required.")
    @Size(max = 80, message = "Display name must be 80 characters or fewer.")
    private String displayName;

    @Email(message = "Enter a valid email address.")
    @Size(max = 254, message = "Email must be 254 characters or fewer.")
    private String email;

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
