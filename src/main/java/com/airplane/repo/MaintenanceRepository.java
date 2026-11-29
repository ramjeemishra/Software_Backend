package com.airplane.repo;

import com.airplane.model.MaintenanceRecord;
import com.airplane.model.MaintenanceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface MaintenanceRepository extends JpaRepository<MaintenanceRecord, Long> {

    /** True if the aircraft has active maintenance whose window overlaps [from, to). */
    @Query("""
        select count(m) > 0 from MaintenanceRecord m
        where m.aircraft.id = :aircraftId and m.status in :statuses
          and m.startTime < :to and m.endTime > :from
          and (:excludeId is null or m.id <> :excludeId)
        """)
    boolean existsOverlap(@Param("aircraftId") Long aircraftId,
                          @Param("from") LocalDateTime from,
                          @Param("to") LocalDateTime to,
                          @Param("statuses") Collection<MaintenanceStatus> statuses,
                          @Param("excludeId") Long excludeId);

    @Query("""
        select distinct m.aircraft.id from MaintenanceRecord m
        where m.status in :statuses and m.startTime < :to and m.endTime > :from
        """)
    List<Long> findBusyAircraftIds(@Param("from") LocalDateTime from,
                                   @Param("to") LocalDateTime to,
                                   @Param("statuses") Collection<MaintenanceStatus> statuses);

    List<MaintenanceRecord> findAllByOrderByStartTimeDesc();
    List<MaintenanceRecord> findByStatusInOrderByStartTime(Collection<MaintenanceStatus> statuses);
    List<MaintenanceRecord> findByAircraftIdOrderByStartTimeDesc(Long aircraftId);
    List<MaintenanceRecord> findByEngineerIdOrderByStartTime(Long engineerId);
    long countByStatus(MaintenanceStatus status);
}
