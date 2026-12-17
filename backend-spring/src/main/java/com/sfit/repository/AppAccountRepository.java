package com.sfit.repository;

import com.sfit.model.AppAccount;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AppAccountRepository extends JpaRepository<AppAccount, String> {

    Optional<AppAccount> findByUsernameIgnoreCase(String username);

    Optional<AppAccount> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from AppAccount account where account.id = :id")
    Optional<AppAccount> findByIdForUpdate(@Param("id") String id);
}
