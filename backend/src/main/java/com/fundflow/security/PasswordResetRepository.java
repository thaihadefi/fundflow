package com.fundflow.security;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Access reset state only after locking the account. */
interface PasswordResetRepository extends JpaRepository<PasswordReset, UUID> {}
