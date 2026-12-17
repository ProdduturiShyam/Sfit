package com.sfit.dto.admin;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public class UpdateUserLimitsRequest {

    @Min(value = 1, message = "Generation limit must be at least 1.")
    @Max(value = 100, message = "Generation limit cannot exceed 100.")
    private int generationLimit;

    @Min(value = 1, message = "Cooldown must be at least 1 minute.")
    @Max(value = 1440, message = "Cooldown cannot exceed 1440 minutes.")
    private int cooldownMinutes;

    public int getGenerationLimit() { return generationLimit; }
    public void setGenerationLimit(int generationLimit) { this.generationLimit = generationLimit; }
    public int getCooldownMinutes() { return cooldownMinutes; }
    public void setCooldownMinutes(int cooldownMinutes) { this.cooldownMinutes = cooldownMinutes; }
}
