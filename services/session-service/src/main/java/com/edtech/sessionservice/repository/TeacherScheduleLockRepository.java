package com.edtech.sessionservice.repository;

import com.edtech.sessionservice.domain.TeacherScheduleLock;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TeacherScheduleLockRepository extends JpaRepository<TeacherScheduleLock, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select scheduleLock from TeacherScheduleLock scheduleLock where scheduleLock.teacherId = :teacherId")
    Optional<TeacherScheduleLock> findByTeacherIdForUpdate(@Param("teacherId") UUID teacherId);
}
