package com.gateway.repository;

import com.gateway.model.Refund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RefundRepository extends JpaRepository<Refund, String> {
    List<Refund> findByPaymentId(String paymentId);
    
    List<Refund> findByPaymentIdAndStatus(String paymentId, String status);
    
    @Query("SELECT COALESCE(SUM(r.amount), 0) FROM Refund r WHERE r.paymentId = :paymentId AND r.status IN ('pending', 'processed')")
    Long getTotalRefundedAmount(@Param("paymentId") String paymentId);
}
