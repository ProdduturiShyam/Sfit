package com.sfit.repository;

import com.sfit.model.GenerationUsageEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GenerationUsageEventRepository extends JpaRepository<GenerationUsageEvent, String> {

    List<GenerationUsageEvent> findTop100ByAccountIdOrderByOccurredAtDesc(String accountId);

    void deleteByAccountId(String accountId);
}
