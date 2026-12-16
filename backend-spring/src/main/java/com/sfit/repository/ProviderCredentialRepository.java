package com.sfit.repository;

import com.sfit.model.ProviderCredential;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderCredentialRepository extends JpaRepository<ProviderCredential, Long> {
}
