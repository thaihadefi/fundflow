package com.fundflow.security;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findByGoogleSubject(String subject);

    // Also protects the first request, before a reset row exists.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AppUser> findLockedByEmail(String email);
}
