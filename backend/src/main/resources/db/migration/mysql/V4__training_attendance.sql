-- Change 5: training sessions and attendance by projector QR code.
CREATE TABLE training_sessions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    title VARCHAR(150) NOT NULL,
    category VARCHAR(20) NOT NULL,
    description VARCHAR(2000),
    starts_at DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    venue VARCHAR(255),
    trainer VARCHAR(255),
    college VARCHAR(255),
    departments VARCHAR(1000),
    passout_year INTEGER,
    mandatory BIT NOT NULL,
    cancelled BIT NOT NULL,
    created_by VARCHAR(255),
    created_at DATETIME(6),
    secret VARCHAR(64) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;
CREATE INDEX idx_training_starts ON training_sessions (starts_at);

CREATE TABLE training_attendance (
    id BIGINT NOT NULL AUTO_INCREMENT,
    session_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    marked_at DATETIME(6),
    method VARCHAR(10),
    marked_by VARCHAR(255),
    PRIMARY KEY (id),
    CONSTRAINT uk_training_attendance UNIQUE (session_id, student_id)
) ENGINE=InnoDB;
CREATE INDEX idx_training_attendance_student ON training_attendance (student_id);
