package com.edtech.sessionservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "teacher_schedule_locks")
public class TeacherScheduleLock {

    @Id
    @Column(name = "teacher_id", nullable = false)
    private UUID teacherId;

    protected TeacherScheduleLock() {
    }

    public TeacherScheduleLock(UUID teacherId) {
        this.teacherId = teacherId;
    }
}
