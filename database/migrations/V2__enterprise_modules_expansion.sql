-- ============================================================================
-- Migration V2: Enterprise Modules Expansion (Modules 1-16)
-- Target: MySQL 8.0+ (Idempotent expansion over base database/schema.sql V1)
-- ============================================================================

-- 1. Role Expansion
INSERT IGNORE INTO roles (role_code, role_name, description) VALUES
('HYGIENE_SUPERVISOR', 'Hygiene & Environmental Supervisor', 'Cleaning verification, checklists, ward hygiene and readiness governance');

-- 2. Extend existing Inventory, Tasks, Waste Logs, and Audit Logs tables (MySQL 8.0+ idempotent helper)
DROP PROCEDURE IF EXISTS _sh_add_col_if_missing;
DELIMITER $$
CREATE PROCEDURE _sh_add_col_if_missing(IN tbl VARCHAR(64), IN col VARCHAR(64), IN ddl TEXT)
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

CALL _sh_add_col_if_missing('inventory', 'expiry_date', 'DATE NULL');
CALL _sh_add_col_if_missing('inventory', 'supplier_name', 'VARCHAR(150) NULL');
CALL _sh_add_col_if_missing('inventory', 'supplier_contact', 'VARCHAR(100) NULL');
CALL _sh_add_col_if_missing('inventory', 'batch_number', 'VARCHAR(100) NULL');
CALL _sh_add_col_if_missing('inventory', 'location_name', "VARCHAR(150) NULL DEFAULT 'Central Hospital Depot'");
CALL _sh_add_col_if_missing('inventory', 'notes', 'TEXT NULL');

CALL _sh_add_col_if_missing('tasks', 'deadline_at', 'DATETIME NULL DEFAULT NULL');

ALTER TABLE waste_logs MODIFY COLUMN collected_by_user_id BIGINT NULL;
CALL _sh_add_col_if_missing('waste_logs', 'waste_bin_id', 'BIGINT NULL');
CALL _sh_add_col_if_missing('waste_logs', 'manifest_number', 'VARCHAR(80) NULL');
CALL _sh_add_col_if_missing('waste_logs', 'responsible_staff_name', 'VARCHAR(150) NULL');
CALL _sh_add_col_if_missing('waste_logs', 'workflow_status', "VARCHAR(40) NULL DEFAULT 'COLLECTED'");
CALL _sh_add_col_if_missing('waste_logs', 'segregation_verified', 'TINYINT(1) NULL DEFAULT 1');
CALL _sh_add_col_if_missing('waste_logs', 'disposed_at', 'DATETIME NULL');
CALL _sh_add_col_if_missing('waste_logs', 'notes', 'TEXT NULL');

CALL _sh_add_col_if_missing('audit_logs', 'actor_name', 'VARCHAR(150) NULL');

DROP PROCEDURE IF EXISTS _sh_add_col_if_missing;

-- 3. New Operational Tables
CREATE TABLE IF NOT EXISTS maintenance_requests (
    request_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_code VARCHAR(50) NOT NULL UNIQUE,
    equipment_id BIGINT NULL,
    ward_id INT NULL,
    room_id BIGINT NULL,
    title VARCHAR(200) NOT NULL,
    problem_description TEXT NOT NULL,
    maintenance_type VARCHAR(50) NOT NULL DEFAULT 'CORRECTIVE_BREAKDOWN',
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    requested_by_user_id BIGINT NULL,
    requested_by_name VARCHAR(120) NULL,
    assigned_to_user_id BIGINT NULL,
    assigned_technician_name VARCHAR(120) NULL,
    scheduled_date DATE NULL,
    started_at DATETIME NULL,
    completed_at DATETIME NULL,
    downtime_minutes BIGINT NULL DEFAULT 0,
    preventive_interval_days INT NULL,
    resolution_notes TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_maint_req_equipment FOREIGN KEY (equipment_id) REFERENCES equipment (equipment_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_maint_req_ward FOREIGN KEY (ward_id) REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_maint_req_room FOREIGN KEY (room_id) REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_maint_req_requester FOREIGN KEY (requested_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_maint_req_assignee FOREIGN KEY (assigned_to_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS inventory_transactions (
    transaction_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_id BIGINT NOT NULL,
    transaction_type VARCHAR(30) NOT NULL,
    quantity_change INT NOT NULL,
    stock_before INT NOT NULL,
    stock_after INT NOT NULL,
    ward_id INT NULL,
    reference_code VARCHAR(80) NULL,
    performed_by_user_id BIGINT NULL,
    performed_by_name VARCHAR(120) NULL,
    notes TEXT NULL,
    transaction_at DATETIME NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_inv_tx_item FOREIGN KEY (item_id) REFERENCES inventory (item_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_inv_tx_ward FOREIGN KEY (ward_id) REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_inv_tx_user FOREIGN KEY (performed_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS waste_category_configs (
    config_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    category_code VARCHAR(50) NOT NULL UNIQUE,
    display_name VARCHAR(120) NOT NULL,
    bag_color VARCHAR(40) NOT NULL,
    color_hex VARCHAR(20) NOT NULL DEFAULT '#f59e0b',
    compliance_standard VARCHAR(150) NULL,
    max_retention_hours INT NOT NULL DEFAULT 24,
    disposal_method VARCHAR(150) NOT NULL,
    segregation_instructions TEXT NULL,
    active TINYINT(1) NOT NULL DEFAULT 1,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS waste_bins (
    bin_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bin_code VARCHAR(60) NOT NULL UNIQUE,
    bin_name VARCHAR(150) NOT NULL,
    qr_code_identifier VARCHAR(100) NOT NULL UNIQUE,
    waste_category VARCHAR(50) NOT NULL,
    ward_id INT NULL,
    room_id BIGINT NULL,
    location_name VARCHAR(150) NULL,
    capacity_kg DECIMAL(6,2) NOT NULL DEFAULT 25.00,
    current_weight_kg DECIMAL(6,2) NOT NULL DEFAULT 0.00,
    fill_percentage INT NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL DEFAULT 'ACTIVE_NORMAL',
    last_emptied_at DATETIME NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_waste_bin_ward FOREIGN KEY (ward_id) REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_waste_bin_room FOREIGN KEY (room_id) REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS cleaning_checklists (
    checklist_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    checklist_code VARCHAR(60) NOT NULL UNIQUE,
    checklist_name VARCHAR(150) NOT NULL,
    task_id BIGINT NULL,
    cleaning_log_id BIGINT NULL,
    room_id BIGINT NULL,
    items_json TEXT NOT NULL,
    total_items INT NOT NULL DEFAULT 0,
    completed_items INT NOT NULL DEFAULT 0,
    completion_percentage DECIMAL(5,2) NULL DEFAULT 0.00,
    all_required_passed TINYINT(1) NOT NULL DEFAULT 0,
    verified_by_user_id BIGINT NULL,
    verified_at DATETIME NULL,
    notes TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS cleaning_schedules (
    schedule_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    schedule_code VARCHAR(60) NOT NULL UNIQUE,
    schedule_name VARCHAR(150) NOT NULL,
    room_id BIGINT NULL,
    ward_id INT NULL,
    location_type VARCHAR(30) NOT NULL DEFAULT 'ROOM',
    cleaning_method VARCHAR(50) NOT NULL DEFAULT 'STANDARD_SANITIZATION',
    frequency_hours INT NOT NULL DEFAULT 12,
    is_deep_cleaning TINYINT(1) NOT NULL DEFAULT 0,
    assigned_staff_id BIGINT NULL,
    checklist_template_json TEXT NULL,
    next_due_at DATETIME NOT NULL,
    last_executed_at DATETIME NULL,
    active TINYINT(1) NOT NULL DEFAULT 1,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS qr_scan_logs (
    scan_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    qr_code_identifier VARCHAR(150) NOT NULL,
    resource_type VARCHAR(50) NOT NULL,
    resource_id BIGINT NULL,
    action_performed VARCHAR(100) NOT NULL,
    scanned_by_user_id BIGINT NULL,
    scanned_by_name VARCHAR(120) NULL,
    status_after_scan VARCHAR(80) NULL,
    location_context VARCHAR(150) NULL,
    notes TEXT NULL,
    scanned_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS room_readiness_logs (
    readiness_log_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    ward_id INT NULL,
    readiness_status VARCHAR(30) NOT NULL,
    readiness_score DECIMAL(5,2) NOT NULL,
    cleaning_complete TINYINT(1) NOT NULL DEFAULT 0,
    hygiene_passed TINYINT(1) NOT NULL DEFAULT 0,
    linen_ready TINYINT(1) NOT NULL DEFAULT 0,
    equipment_ready TINYINT(1) NOT NULL DEFAULT 0,
    waste_cleared TINYINT(1) NOT NULL DEFAULT 0,
    missing_requirements TEXT NULL,
    evaluated_by_user_id BIGINT NULL,
    evaluated_by_name VARCHAR(120) NULL,
    evaluated_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ward_hygiene_logs (
    hygiene_log_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ward_id INT NOT NULL,
    hygiene_score DECIMAL(5,2) NOT NULL,
    cleaning_completion_rate DECIMAL(5,2) NOT NULL,
    pending_cleaning_tasks INT NOT NULL DEFAULT 0,
    hygiene_violations INT NOT NULL DEFAULT 0,
    linen_availability_rate DECIMAL(5,2) NOT NULL,
    equipment_readiness_rate DECIMAL(5,2) NOT NULL,
    ready_rooms_count INT NOT NULL DEFAULT 0,
    total_rooms_count INT NOT NULL DEFAULT 0,
    recorded_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS system_alerts (
    alert_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    alert_code VARCHAR(80) NOT NULL UNIQUE,
    alert_type VARCHAR(50) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'WARNING',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    title VARCHAR(200) NOT NULL,
    message TEXT NOT NULL,
    resource_type VARCHAR(50) NULL,
    resource_id BIGINT NULL,
    resource_code VARCHAR(80) NULL,
    ward_id INT NULL,
    room_id BIGINT NULL,
    acknowledged_by_user_id BIGINT NULL,
    acknowledged_by_name VARCHAR(120) NULL,
    acknowledged_at DATETIME NULL,
    resolved_by_user_id BIGINT NULL,
    resolved_at DATETIME NULL,
    resolution_notes TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS hospital_settings (
    setting_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    setting_key VARCHAR(100) NOT NULL UNIQUE,
    setting_value TEXT NOT NULL,
    category VARCHAR(50) NOT NULL DEFAULT 'GENERAL',
    description VARCHAR(255) NULL,
    updated_by_user_id BIGINT NULL,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ml_predictions (
    prediction_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    prediction_type VARCHAR(60) NOT NULL,
    target_scope VARCHAR(120) NOT NULL,
    target_id BIGINT NULL,
    model_name VARCHAR(100) NOT NULL,
    model_version VARCHAR(40) NULL DEFAULT '1.0.0',
    confidence_score DECIMAL(5,4) NULL,
    predicted_value DECIMAL(12,4) NULL,
    predicted_label VARCHAR(100) NULL,
    input_summary_json TEXT NULL,
    prediction_details_json TEXT NULL,
    explanation TEXT NULL,
    recommendation TEXT NULL,
    insufficient_data TINYINT(1) NOT NULL DEFAULT 0,
    generated_by_user_id BIGINT NULL,
    generated_at DATETIME NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
