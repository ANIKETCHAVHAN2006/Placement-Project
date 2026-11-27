-- Change 3: Excel import of the student list and past placements, with undo.
CREATE TABLE data_imports (
    id BIGINT NOT NULL AUTO_INCREMENT,
    kind VARCHAR(20) NOT NULL,
    file_name VARCHAR(255),
    college VARCHAR(255),
    created_by VARCHAR(255),
    created_at DATETIME(6),
    created INTEGER NOT NULL,
    updated INTEGER NOT NULL,
    skipped INTEGER NOT NULL,
    undone_at DATETIME(6),
    undone_by VARCHAR(255),
    PRIMARY KEY (id)
) ENGINE=InnoDB;
-- Which import added a student or placement record (empty for everything else).
ALTER TABLE students ADD COLUMN import_batch_id BIGINT;
ALTER TABLE placements ADD COLUMN import_batch_id BIGINT;
CREATE INDEX idx_students_import_batch ON students (import_batch_id);
CREATE INDEX idx_placements_import_batch ON placements (import_batch_id);
