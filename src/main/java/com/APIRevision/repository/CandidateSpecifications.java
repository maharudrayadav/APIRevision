package com.APIRevision.repository;

import com.APIRevision.model.Candidate;
import com.APIRevision.model.CandidateStatus;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;

public final class CandidateSpecifications {

    private CandidateSpecifications() {}

    public static Specification<Candidate> hasSearchQuery(String q) {
        if (q == null || q.isBlank()) return null;
        String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("fullName")), pattern),
                cb.like(cb.lower(root.get("email")), pattern),
                cb.like(cb.lower(root.get("location")), pattern)
        );
    }

    public static Specification<Candidate> hasStatus(CandidateStatus status) {
        if (status == null) return null;
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Candidate> hasLocation(String location) {
        if (location == null || location.isBlank()) return null;
        String pattern = "%" + location.trim().toLowerCase(Locale.ROOT) + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.get("location")), pattern);
    }

    public static Specification<Candidate> minExperience(Integer minYears) {
        if (minYears == null) return null;
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("yearsOfExperience"), minYears);
    }

    public static Specification<Candidate> maxExperience(Integer maxYears) {
        if (maxYears == null) return null;
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("yearsOfExperience"), maxYears);
    }

    public static Specification<Candidate> hasSkill(String skill) {
        if (skill == null || skill.isBlank()) return null;
        String normalized = skill.trim().toLowerCase(Locale.ROOT);
        return (root, query, cb) -> {
            if (query != null) {
                query.distinct(true);
            }
            Join<Candidate, String> skillJoin = root.join("skills", JoinType.INNER);
            return cb.equal(cb.lower(skillJoin), normalized);
        };
    }
}