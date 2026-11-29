package com.airplane.repo;

import com.airplane.model.Payment;
import com.airplane.model.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String key);
    List<Payment> findByBookingIdOrderByCreatedAt(Long bookingId);
    List<Payment> findAllByOrderByCreatedAtDesc();

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.booking.id = :bid and p.status = :status")
    BigDecimal sumByBookingAndStatus(@Param("bid") Long bookingId, @Param("status") PaymentStatus status);

    @Query("select p from Payment p where p.status = :status and p.createdAt >= :from and p.createdAt < :to")
    List<Payment> findByStatusBetween(@Param("status") PaymentStatus status, @Param("from") Instant from, @Param("to") Instant to);
}
