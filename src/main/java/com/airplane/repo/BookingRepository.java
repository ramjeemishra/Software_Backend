package com.airplane.repo;

import com.airplane.model.Booking;
import com.airplane.model.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    /** True if the aircraft already has a live booking whose slot overlaps [from, to). */
    @Query("""
        select count(b) > 0 from Booking b
        where b.aircraft.id = :aircraftId and b.status in :statuses
          and b.departureTime < :to and b.arrivalTime > :from
          and (:excludeId is null or b.id <> :excludeId)
        """)
    boolean existsOverlap(@Param("aircraftId") Long aircraftId,
                          @Param("from") LocalDateTime from,
                          @Param("to") LocalDateTime to,
                          @Param("statuses") Collection<BookingStatus> statuses,
                          @Param("excludeId") Long excludeId);

    @Query("""
        select distinct b.aircraft.id from Booking b
        where b.status in :statuses and b.departureTime < :to and b.arrivalTime > :from
        """)
    List<Long> findBusyAircraftIds(@Param("from") LocalDateTime from,
                                   @Param("to") LocalDateTime to,
                                   @Param("statuses") Collection<BookingStatus> statuses);

    @Query("""
        select b from Booking b
        where b.status in :statuses and b.departureTime < :to and b.arrivalTime > :from
        order by b.departureTime
        """)
    List<Booking> findOverlappingRange(@Param("from") LocalDateTime from,
                                       @Param("to") LocalDateTime to,
                                       @Param("statuses") Collection<BookingStatus> statuses);

    @Query("""
        select b from Booking b
        where b.status = :status and b.departureTime >= :from and b.departureTime < :to
        order by b.departureTime
        """)
    List<Booking> findDeparting(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                                @Param("status") BookingStatus status);

    List<Booking> findByCustomerIdOrderByDepartureTimeDesc(Long customerId);
    List<Booking> findAllByOrderByCreatedAtDesc();
    List<Booking> findByStatusOrderByDepartureTime(BookingStatus status);
    List<Booking> findByAircraftIdOrderByDepartureTime(Long aircraftId);
    Optional<Booking> findByBookingRef(String bookingRef);
    long countByStatus(BookingStatus status);
}
