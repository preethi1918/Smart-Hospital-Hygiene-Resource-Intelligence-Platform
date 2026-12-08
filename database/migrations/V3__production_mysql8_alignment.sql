-- ============================================================================
-- Migration V3: Production MySQL 8.0+ Alignment & History Tables
-- Safe & idempotent for upgrading existing MySQL instances to match JPA entities
-- ============================================================================

DROP PROCEDURE IF EXISTS _sh_v3_add_col;
DELIMITER $$
CREATE PROCEDURE _sh_v3_add_col(IN tbl VARCHAR(64), IN col VARCHAR(64), IN ddl TEXT)
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = tbl AND COLUMN_NAME = col
    ) THEN
        SET @sql_stmt = CONCAT('ALTER TABLE `', tbl, '` ADD COLUMN `', col, '` ', ddl);
        PREPARE stmt FROM @sql_stmt;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

-- Linen alignment
CALL _sh_v3_add_col('linen', 'linen_code', 'VARCHAR(100) NULL');
CALL _sh_v3_add_col('linen', 'status', "VARCHAR(50) NOT NULL DEFAULT 'CLEAN'");
CALL _sh_v3_add_col('linen', 'current_location', "VARCHAR(150) NOT NULL DEFAULT 'Central Linen Storage'");
CALL _sh_v3_add_col('linen', 'wash_cycle_count', 'INT NOT NULL DEFAULT 0');
CALL _sh_v3_add_col('linen', 'max_wash_cycles', 'INT NOT NULL DEFAULT 60');
CALL _sh_v3_add_col('linen', 'issue_date', 'DATE NULL');
CALL _sh_v3_add_col('linen', 'last_washed_date', 'DATE NULL');
CALL _sh_v3_add_col('linen', 'damage_status', "VARCHAR(50) NOT NULL DEFAULT 'NONE'");
CALL _sh_v3_add_col('linen', 'damage_notes', 'VARCHAR(500) NULL');
ALTER TABLE linen MODIFY COLUMN linen_type VARCHAR(50) NOT NULL;
UPDATE linen SET linen_code = CONCAT('LN-', linen_id) WHERE linen_code IS NULL OR linen_code = '';
UPDATE linen SET issue_date = CURRENT_DATE() WHERE issue_date IS NULL;

-- Equipment alignment
CALL _sh_v3_add_col('equipment', 'location_name', 'VARCHAR(200) NULL');
CALL _sh_v3_add_col('equipment', 'status', "VARCHAR(50) NOT NULL DEFAULT 'AVAILABLE'");
CALL _sh_v3_add_col('equipment', 'purchase_date', 'DATE NULL');
CALL _sh_v3_add_col('equipment', 'condition_status', "VARCHAR(50) NOT NULL DEFAULT 'GOOD'");
CALL _sh_v3_add_col('equipment', 'model_number', 'VARCHAR(100) NULL');
CALL _sh_v3_add_col('equipment', 'manufacturer', 'VARCHAR(150) NULL');
CALL _sh_v3_add_col('equipment', 'notes', 'TEXT NULL');

-- Tasks & Cleaning & Maintenance Logs alignment
CALL _sh_v3_add_col('tasks', 'location_name', 'VARCHAR(200) NULL');
CALL _sh_v3_add_col('tasks', 'location_type', "VARCHAR(50) NULL DEFAULT 'ROOM'");
CALL _sh_v3_add_col('tasks', 'target_qr_code', 'VARCHAR(100) NULL');
CALL _sh_v3_add_col('tasks', 'assigned_staff_name', 'VARCHAR(150) NULL');
CALL _sh_v3_add_col('tasks', 'completed_by_staff_name', 'VARCHAR(150) NULL');
CALL _sh_v3_add_col('tasks', 'verified_by_staff_name', 'VARCHAR(150) NULL');
CALL _sh_v3_add_col('tasks', 'notes', 'TEXT NULL');
ALTER TABLE tasks MODIFY COLUMN task_type VARCHAR(50) NOT NULL;
ALTER TABLE tasks MODIFY COLUMN status VARCHAR(50) NOT NULL DEFAULT 'PENDING';
ALTER TABLE tasks MODIFY COLUMN assigned_by_user_id BIGINT NULL;

CALL _sh_v3_add_col('cleaning_logs', 'location_name', 'VARCHAR(200) NULL');
CALL _sh_v3_add_col('cleaning_logs', 'location_type', "VARCHAR(50) NULL DEFAULT 'ROOM'");
CALL _sh_v3_add_col('cleaning_logs', 'performed_by_staff_name', 'VARCHAR(150) NULL');
CALL _sh_v3_add_col('cleaning_logs', 'verified_by_staff_name', 'VARCHAR(150) NULL');
ALTER TABLE cleaning_logs MODIFY COLUMN room_id BIGINT NULL;
ALTER TABLE cleaning_logs MODIFY COLUMN performed_by_user_id BIGINT NULL;
ALTER TABLE cleaning_logs MODIFY COLUMN status VARCHAR(50) NOT NULL DEFAULT 'COMPLETED';
ALTER TABLE cleaning_logs MODIFY COLUMN started_at DATETIME NULL;

CALL _sh_v3_add_col('maintenance_logs', 'performed_by_staff_name', 'VARCHAR(150) NULL');
ALTER TABLE maintenance_logs MODIFY COLUMN performed_by_user_id BIGINT NULL;
ALTER TABLE maintenance_logs MODIFY COLUMN status VARCHAR(50) NOT NULL DEFAULT 'SUCCESSFUL_PASSED';

-- History tables
CREATE TABLE IF NOT EXISTS linen_history (
    history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    linen_id BIGINT NOT NULL,
    action VARCHAR(100) NOT NULL,
    previous_status VARCHAR(50) NULL,
    new_status VARCHAR(50) NULL,
    previous_location VARCHAR(150) NULL,
    new_location VARCHAR(150) NULL,
    assigned_bed_number VARCHAR(100) NULL,
    wash_cycle_count_at_event INT NULL,
    performed_by VARCHAR(100) NULL,
    notes VARCHAR(1000) NULL,
    recorded_at DATETIME NOT NULL,
    CONSTRAINT fk_linen_hist_linen FOREIGN KEY (linen_id) REFERENCES linen (linen_id) ON DELETE CASCADE ON UPDATE CASCADE,
    INDEX idx_linen_hist_time (recorded_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS equipment_history (
    history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    equipment_id BIGINT NOT NULL,
    action VARCHAR(100) NOT NULL,
    previous_status VARCHAR(50) NULL,
    new_status VARCHAR(50) NULL,
    previous_location VARCHAR(150) NULL,
    new_location VARCHAR(150) NULL,
    previous_condition VARCHAR(50) NULL,
    new_condition VARCHAR(50) NULL,
    performed_by VARCHAR(100) NULL,
    notes TEXT NULL,
    recorded_at DATETIME NOT NULL,
    CONSTRAINT fk_equip_hist_equip FOREIGN KEY (equipment_id) REFERENCES equipment (equipment_id) ON DELETE CASCADE ON UPDATE CASCADE,
    INDEX idx_equip_hist_time (recorded_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

DROP PROCEDURE IF EXISTS _sh_v3_add_col;
