package com.airplane.repo;

import com.airplane.model.BookingCharge;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BookingChargeRepository extends JpaRepository<BookingCharge, Long> {
    List<BookingCharge> findByBookingIdOrderByCreatedAt(Long bookingId);
}
