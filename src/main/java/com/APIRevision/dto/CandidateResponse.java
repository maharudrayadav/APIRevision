package com.APIRevision.dto;

import com.APIRevision.model.Candidate;
import com.APIRevision.model.CandidateStatus;

import java.time.Instant;
import java.util.Set;

public record CandidateResponse(
        Long id,
        String fullName,
        String email,
        String location,
        Integer yearsOfExperience,
        CandidateStatus status,
        Set<String> skills,
        Instant createdAt,
        Instant updatedAt
) {
    public static CandidateResponse from(Candidate c) {
        return new CandidateResponse(
                c.getId(),
                c.getFullName(),
                c.getEmail(),
                c.getLocation(),
                c.getYearsOfExperience(),
                c.getStatus(),
                c.getSkills() == null ? Set.of() : Set.copyOf(c.getSkills()),
                c.getCreatedAt(),
                c.getUpdatedAt()
        );
    }
}