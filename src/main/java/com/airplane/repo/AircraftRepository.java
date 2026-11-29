package com.airplane.repo;

import com.airplane.model.Aircraft;
import com.airplane.model.AircraftStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface AircraftRepository extends JpaRepository<Aircraft, Long> {
    boolean existsByRegistrationIgnoreCase(String registration);
    Optional<Aircraft> findByRegistrationIgnoreCase(String registration);
    List<Aircraft> findAllByOrderByRegistration();
    long countByStatus(AircraftStatus status);

    /** Row lock so two bookings (or a booking and a maintenance window) for one aircraft are checked one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Aircraft a where a.id = :id")
    Optional<Aircraft> findByIdForUpdate(@Param("id") Long id);
}
