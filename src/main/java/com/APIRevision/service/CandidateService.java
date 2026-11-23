package com.APIRevision.service;

import com.APIRevision.dto.CandidateRequest;
import com.APIRevision.dto.CandidateResponse;
import com.APIRevision.model.Candidate;
import com.APIRevision.model.CandidateStatus;
import com.APIRevision.repository.CandidateRepository;
import com.APIRevision.repository.CandidateSpecifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class CandidateService {

    private static final Logger log = LoggerFactory.getLogger(CandidateService.class);
    private final CandidateRepository repository;

    public CandidateService(CandidateRepository repository) {
        this.repository = repository;
    }

    public CandidateResponse create(CandidateRequest req) {
        String normalizedEmail = req.email().trim().toLowerCase(Locale.ROOT);
        if (repository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateEmailException("Candidate with email already exists: " + normalizedEmail);
        }

        Candidate c = new Candidate();
        applyRequest(c, req, normalizedEmail);
        Candidate saved = repository.save(c);
        log.info("Created candidate id={}", saved.getId());
        return CandidateResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public CandidateResponse getById(Long id) {
        Candidate c = findCandidateOrThrow(id);
        return CandidateResponse.from(c);
    }

    public CandidateResponse update(Long id, CandidateRequest req) {
        Candidate existing = findCandidateOrThrow(id);
        String normalizedEmail = req.email().trim().toLowerCase(Locale.ROOT);

        repository.findByEmailIgnoreCase(normalizedEmail)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new DuplicateEmailException("Email already in use by another candidate: " + normalizedEmail);
                });

        applyRequest(existing, req, normalizedEmail);
        Candidate saved = repository.save(existing);
        log.info("Updated candidate id={}", saved.getId());
        return CandidateResponse.from(saved);
    }

    public void delete(Long id) {
        Candidate existing = findCandidateOrThrow(id);
        repository.delete(existing);
        log.info("Deleted candidate id={}", id);
    }

    @Transactional(readOnly = true)
    public Page<CandidateResponse> searchAndFilter(
            String query,
            CandidateStatus status,
            String location,
            Integer minExperience,
            Integer maxExperience,
            String skill,
            Pageable pageable
    ) {
        if (minExperience != null && maxExperience != null && minExperience > maxExperience) {
            throw new IllegalArgumentException("minExperience cannot be greater than maxExperience");
        }

        Specification<Candidate> spec = Specification
                .where(CandidateSpecifications.hasSearchQuery(query))
                .and(CandidateSpecifications.hasStatus(status))
                .and(CandidateSpecifications.hasLocation(location))
                .and(CandidateSpecifications.minExperience(minExperience))
                .and(CandidateSpecifications.maxExperience(maxExperience))
                .and(CandidateSpecifications.hasSkill(skill));

        return repository.findAll(spec, pageable).map(CandidateResponse::from);
    }

    private Candidate findCandidateOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Candidate not found with id: " + id));
    }

    private void applyRequest(Candidate target, CandidateRequest req, String normalizedEmail) {
        target.setFullName(req.fullName().trim());
        target.setEmail(normalizedEmail);
        target.setLocation(req.location() == null ? null : req.location().trim());
        target.setYearsOfExperience(req.yearsOfExperience());
        target.setStatus(req.status() != null ? req.status() : CandidateStatus.NEW);

        Set<String> normalizedSkills = req.skills().stream()
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
        target.setSkills(normalizedSkills);
    }

    public static class DuplicateEmailException extends RuntimeException {
        public DuplicateEmailException(String message) {
            super(message);
        }
    }
}