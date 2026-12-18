package com.sfit.repository;

import com.sfit.model.AccessRequest;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AccessRequestRepository extends JpaRepository<AccessRequest, String> {

    List<AccessRequest> findByStatusOrderBySubmittedAtAsc(String status);

    boolean existsByUsernameIgnoreCaseAndStatus(String username, String status);

    boolean existsByEmailIgnoreCaseAndStatus(String email, String status);

    void deleteByAccountIdOrUsernameIgnoreCaseOrEmailIgnoreCase(
            String accountId,
            String username,
            String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select request from AccessRequest request where request.id = :id")
    Optional<AccessRequest> findByIdForUpdate(@Param("id") String id);
}
