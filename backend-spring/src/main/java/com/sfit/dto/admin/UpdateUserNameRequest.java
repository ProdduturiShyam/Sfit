package com.sfit.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class UpdateUserNameRequest {

    @NotBlank(message = "Display name is required.")
    @Size(max = 80, message = "Display name must be 80 characters or fewer.")
    private String displayName;

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
}
