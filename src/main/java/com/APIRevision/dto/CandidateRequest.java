package com.APIRevision.dto;

import com.APIRevision.model.CandidateStatus;
import jakarta.validation.constraints.*;
import java.util.Set;

public record CandidateRequest(
        @NotBlank(message = "Full name is required")
        @Size(max = 120, message = "Full name must be at most 120 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid email address")
        @Size(max = 180, message = "Email must be at most 180 characters")
        String email,

        @Size(max = 120, message = "Location must be at most 120 characters")
        String location,

        @NotNull(message = "Years of experience is required")
        @Min(value = 0, message = "Years of experience cannot be negative")
        @Max(value = 60, message = "Years of experience must be 60 or less")
        Integer yearsOfExperience,

        CandidateStatus status,

        @NotEmpty(message = "At least one skill is required")
        Set<@NotBlank(message = "Skill name cannot be blank") String> skills
) {}