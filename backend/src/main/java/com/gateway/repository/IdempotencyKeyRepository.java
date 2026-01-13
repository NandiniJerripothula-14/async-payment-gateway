package com.gateway.repository;

import com.gateway.model.IdempotencyKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, Long> {
    Optional<IdempotencyKey> findByKeyAndMerchantId(String key, String merchantId);
    
    void deleteByExpiresAtBefore(LocalDateTime now);
}
