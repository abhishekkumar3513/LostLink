package com.lostlink.auth;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface Accounts extends Repository<Account, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> lock(UUID id);

    Optional<Account> findByEmail(String email);

    @Query("select distinct a from Account a join fetch a.roles where a.id = :id and a.verified and not a.suspended")
    Optional<Account> active(UUID id);
}
