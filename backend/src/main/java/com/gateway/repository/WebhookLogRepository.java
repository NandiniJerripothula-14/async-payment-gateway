package com.gateway.repository;

import com.gateway.model.WebhookLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface WebhookLogRepository extends JpaRepository<WebhookLog, UUID> {
    Page<WebhookLog> findByMerchantId(String merchantId, Pageable pageable);
    
    List<WebhookLog> findByStatusAndNextRetryAtBefore(String status, LocalDateTime now);
    
    @Query("SELECT w FROM WebhookLog w WHERE w.merchantId = :merchantId AND w.status = :status")
    Page<WebhookLog> findByMerchantIdAndStatus(@Param("merchantId") String merchantId, 
                                               @Param("status") String status,
                                               Pageable pageable);
}
