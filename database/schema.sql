-- ============================================================================
-- Smart Hospital Hygiene & Resource Intelligence Platform
-- Enterprise Relational Database Schema (MySQL 8.0+)
-- Architecture: 3NF Normalized Relational Design
-- Storage Engine: InnoDB | Character Set: utf8mb4 | Collation: utf8mb4_unicode_ci
-- ============================================================================

CREATE DATABASE IF NOT EXISTS smart_hospital_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE smart_hospital_db;

-- ----------------------------------------------------------------------------
-- Disable foreign key checks during schema creation/migration
-- ----------------------------------------------------------------------------
SET FOREIGN_KEY_CHECKS = 0;

-- Drop tables in reverse dependency order if recreating
DROP TABLE IF EXISTS audit_logs;
DROP TABLE IF EXISTS waste_logs;
DROP TABLE IF EXISTS maintenance_logs;
DROP TABLE IF EXISTS cleaning_logs;
DROP TABLE IF EXISTS tasks;
DROP TABLE IF EXISTS inventory;
DROP TABLE IF EXISTS equipment;
DROP TABLE IF EXISTS linen;
DROP TABLE IF EXISTS beds;
DROP TABLE IF EXISTS rooms;
DROP TABLE IF EXISTS wards;
DROP TABLE IF EXISTS floors;
DROP TABLE IF EXISTS buildings;
DROP TABLE IF EXISTS hospitals;
DROP TABLE IF EXISTS users;
DROP TABLE IF EXISTS roles;

SET FOREIGN_KEY_CHECKS = 1;

-- ============================================================================
-- 1. ROLES TABLE
-- Defines authorization hierarchy & security access levels
-- ============================================================================
CREATE TABLE roles (
    role_id INT AUTO_INCREMENT PRIMARY KEY,
    role_code VARCHAR(50) NOT NULL UNIQUE COMMENT 'Unique machine code e.g. ADMIN, CLEANING_STAFF',
    role_name VARCHAR(100) NOT NULL COMMENT 'Human-readable role designation',
    description VARCHAR(255) NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Hospital staff roles and permission boundaries';

-- ============================================================================
-- 2. USERS TABLE
-- Hospital staff directory (Zero patient information, operational staff only)
-- ============================================================================
CREATE TABLE users (
    user_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    employee_id VARCHAR(50) NOT NULL UNIQUE COMMENT 'Hospital operational badge/employee ID',
    role_id INT NOT NULL COMMENT 'Foreign key to staff role',
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL COMMENT 'Argon2id/Bcrypt secure cryptographic hash',
    phone_number VARCHAR(25) NULL,
    department VARCHAR(100) NOT NULL COMMENT 'e.g. Infection Control, Housekeeping, Biomedical',
    status ENUM('ACTIVE', 'INACTIVE', 'SUSPENDED') NOT NULL DEFAULT 'ACTIVE',
    last_login_at TIMESTAMP NULL DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) 
        REFERENCES roles (role_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    INDEX idx_user_employee_id (employee_id),
    INDEX idx_user_email (email),
    INDEX idx_user_role_id (role_id),
    INDEX idx_user_status (status),
    INDEX idx_user_department (department)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Operational hospital personnel registry';

-- ============================================================================
-- 3. HOSPITALS TABLE
-- Multi-facility root entity
-- ============================================================================
CREATE TABLE hospitals (
    hospital_id INT AUTO_INCREMENT PRIMARY KEY,
    hospital_code VARCHAR(50) NOT NULL UNIQUE COMMENT 'Unique facility identifier code',
    name VARCHAR(200) NOT NULL,
    license_number VARCHAR(100) NOT NULL UNIQUE,
    address_line1 VARCHAR(255) NOT NULL,
    address_line2 VARCHAR(255) NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20) NOT NULL,
    country VARCHAR(100) NOT NULL DEFAULT 'India',
    contact_email VARCHAR(150) NULL,
    contact_phone VARCHAR(25) NULL,
    status ENUM('ACTIVE', 'INACTIVE') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_hospital_code (hospital_code),
    INDEX idx_hospital_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Hospital physical healthcare facility entities';

-- ============================================================================
-- 4. BUILDINGS TABLE
-- Individual wings, blocks, and towers within a hospital campus
-- ============================================================================
CREATE TABLE buildings (
    building_id INT AUTO_INCREMENT PRIMARY KEY,
    hospital_id INT NOT NULL,
    building_code VARCHAR(50) NOT NULL COMMENT 'Unique within hospital e.g. BLD-A, TOWER-SOUTH',
    name VARCHAR(150) NOT NULL,
    total_floors INT NOT NULL DEFAULT 1,
    status ENUM('ACTIVE', 'MAINTENANCE', 'DECOMMISSIONED') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_buildings_hospital FOREIGN KEY (hospital_id) 
        REFERENCES hospitals (hospital_id) ON DELETE CASCADE ON UPDATE CASCADE,
    UNIQUE KEY uk_hospital_building (hospital_id, building_code),
    INDEX idx_building_hospital_id (hospital_id),
    INDEX idx_building_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Physical architectural building towers';

-- ============================================================================
-- 5. FLOORS TABLE
-- Vertical spatial levels within a building
-- ============================================================================
CREATE TABLE floors (
    floor_id INT AUTO_INCREMENT PRIMARY KEY,
    building_id INT NOT NULL,
    floor_number INT NOT NULL COMMENT 'e.g. -1 for Basement, 0 for Ground, 1 for Level 1',
    floor_code VARCHAR(50) NOT NULL COMMENT 'e.g. FLR-02, FLR-B1',
    floor_name VARCHAR(100) NOT NULL,
    status ENUM('ACTIVE', 'RESTRICTED', 'MAINTENANCE') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_floors_building FOREIGN KEY (building_id) 
        REFERENCES buildings (building_id) ON DELETE CASCADE ON UPDATE CASCADE,
    UNIQUE KEY uk_building_floor (building_id, floor_number),
    INDEX idx_floor_building_id (building_id),
    INDEX idx_floor_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Building vertical floor levels';

-- ============================================================================
-- 6. WARDS TABLE
-- Clinical and operational departmental zones (e.g. OT, ICU, ER, General)
-- ============================================================================
CREATE TABLE wards (
    ward_id INT AUTO_INCREMENT PRIMARY KEY,
    floor_id INT NOT NULL,
    ward_code VARCHAR(50) NOT NULL UNIQUE COMMENT 'Unique zone code e.g. WRD-ICU-A',
    name VARCHAR(150) NOT NULL,
    ward_type ENUM(
        'ICU',
        'NICU',
        'OPERATION_THEATRE',
        'EMERGENCY_TRAUMA',
        'GENERAL_WARD',
        'ISOLATION',
        'LABORATORY',
        'PEDIATRIC'
    ) NOT NULL,
    hygiene_target_score DECIMAL(5,2) NOT NULL DEFAULT 95.00 COMMENT 'Target score percentage (0-100)',
    current_hygiene_score DECIMAL(5,2) NOT NULL DEFAULT 100.00 COMMENT 'Aggregated hygiene health rating',
    status ENUM('ACTIVE', 'QUARANTINED', 'CLEANING_IN_PROGRESS', 'CLOSED') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_wards_floor FOREIGN KEY (floor_id) 
        REFERENCES floors (floor_id) ON DELETE CASCADE ON UPDATE CASCADE,
    INDEX idx_ward_floor_id (floor_id),
    INDEX idx_ward_type (ward_type),
    INDEX idx_ward_status (status),
    INDEX idx_ward_hygiene_score (current_hygiene_score)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Hospital wards and specialized clinical care zones';

-- ============================================================================
-- 7. ROOMS TABLE
-- Physical rooms with QR identifiers, pressure barriers & readiness states
-- ============================================================================
CREATE TABLE rooms (
    room_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ward_id INT NOT NULL,
    room_number VARCHAR(50) NOT NULL COMMENT 'Physical room identifier e.g. OT-1, ICU-104',
    room_type ENUM(
        'PATIENT_ROOM',
        'SURGICAL_SUITE',
        'ISOLATION_ROOM',
        'SCRUB_STATION',
        'NURSE_STATION',
        'DECONTAMINATION_BAY',
        'STORAGE'
    ) NOT NULL,
    qr_code_identifier VARCHAR(100) NOT NULL UNIQUE COMMENT 'Unique cryptographically verifiable QR payload',
    airflow_type ENUM(
        'POSITIVE_PRESSURE',
        'NEGATIVE_PRESSURE',
        'STANDARD_LAMINAR',
        'NATURAL'
    ) NOT NULL DEFAULT 'STANDARD_LAMINAR',
    readiness_status ENUM(
        'READY_FOR_USE',
        'OCCUPIED',
        'DIRTY_PENDING_CLEAN',
        'DISINFECTION_IN_PROGRESS',
        'MAINTENANCE_REQUIRED'
    ) NOT NULL DEFAULT 'READY_FOR_USE',
    last_cleaned_at TIMESTAMP NULL DEFAULT NULL,
    last_disinfected_at TIMESTAMP NULL DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_rooms_ward FOREIGN KEY (ward_id) 
        REFERENCES wards (ward_id) ON DELETE CASCADE ON UPDATE CASCADE,
    UNIQUE KEY uk_ward_room_number (ward_id, room_number),
    INDEX idx_room_ward_id (ward_id),
    INDEX idx_room_qr_code (qr_code_identifier),
    INDEX idx_room_readiness_status (readiness_status),
    INDEX idx_room_type (room_type),
    INDEX idx_room_last_cleaned (last_cleaned_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Individual hospital rooms and sterilization chambers';

-- ============================================================================
-- 8. BEDS TABLE
-- Inpatient and ICU bed assets (Zero patient PII, operational tracking only)
-- ============================================================================
CREATE TABLE beds (
    bed_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    bed_number VARCHAR(50) NOT NULL COMMENT 'e.g. BED-01, BED-02A',
    qr_code_identifier VARCHAR(100) NOT NULL UNIQUE COMMENT 'Unique QR code adhered to bed frame',
    bed_type ENUM(
        'ICU_ELECTRIC',
        'ISOLATION_NEGATIVE',
        'STANDARD_INPATIENT',
        'NEONATAL_INCUBATOR',
        'EMERGENCY_TROLLEY'
    ) NOT NULL,
    operational_status ENUM(
        'VACANT_CLEAN',
        'OCCUPIED',
        'DIRTY_PENDING_STRIP',
        'MAINTENANCE_OUT_OF_SERVICE'
    ) NOT NULL DEFAULT 'VACANT_CLEAN',
    current_occupancy_reference VARCHAR(100) NULL COMMENT 'Anonymous operational encounter ID (Zero patient PII)',
    last_bedsheet_change_at TIMESTAMP NULL DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_beds_room FOREIGN KEY (room_id) 
        REFERENCES rooms (room_id) ON DELETE CASCADE ON UPDATE CASCADE,
    UNIQUE KEY uk_room_bed_number (room_id, bed_number),
    INDEX idx_bed_room_id (room_id),
    INDEX idx_bed_qr_code (qr_code_identifier),
    INDEX idx_bed_operational_status (operational_status),
    INDEX idx_bed_type (bed_type),
    INDEX idx_bed_last_change (last_bedsheet_change_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Hospital beds and clinical incubator units';

-- ============================================================================
-- 9. LINEN TABLE
-- Reusable linen assets tracked via RFID/Barcodes and wash cycles
-- ============================================================================
CREATE TABLE linen (
    linen_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    linen_code VARCHAR(100) NOT NULL UNIQUE COMMENT 'Unique linen asset tag e.g. LN-ICU-001',
    rfid_tag_or_barcode VARCHAR(100) NULL UNIQUE COMMENT 'RFID chip or sewn barcode identifier',
    linen_type VARCHAR(50) NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'CLEAN',
    current_location VARCHAR(150) NOT NULL DEFAULT 'Central Linen Storage',
    assigned_bed_id BIGINT NULL,
    assigned_ward_id INT NULL,
    wash_cycle_count INT NOT NULL DEFAULT 0,
    lifecycle_wash_count INT NOT NULL DEFAULT 0,
    max_wash_cycles INT NOT NULL DEFAULT 60,
    max_recommended_wash_cycles INT NOT NULL DEFAULT 60,
    issue_date DATE NOT NULL,
    last_washed_date DATE NULL DEFAULT NULL,
    damage_status VARCHAR(50) NOT NULL DEFAULT 'NONE',
    damage_notes VARCHAR(500) NULL,
    hygiene_state ENUM(
        'CLEAN_STERILIZED',
        'IN_USE',
        'SOILED_CONTAMINATED',
        'IN_LAUNDRY',
        'INSPECTION_PENDING',
        'DISCARDED'
    ) NOT NULL DEFAULT 'CLEAN_STERILIZED',
    last_washed_at TIMESTAMP NULL DEFAULT NULL,
    last_sterilized_at TIMESTAMP NULL DEFAULT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_linen_bed FOREIGN KEY (assigned_bed_id) 
        REFERENCES beds (bed_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_linen_ward FOREIGN KEY (assigned_ward_id) 
        REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_linen_code (linen_code),
    INDEX idx_linen_rfid (rfid_tag_or_barcode),
    INDEX idx_linen_assigned_bed (assigned_bed_id),
    INDEX idx_linen_assigned_ward (assigned_ward_id),
    INDEX idx_linen_hygiene_state (hygiene_state),
    INDEX idx_linen_type (linen_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Reusable hospital linen tracking and laundry cycle management';

-- ============================================================================
-- 10. EQUIPMENT TABLE
-- Biomedical and disinfection equipment fleet
-- ============================================================================
CREATE TABLE equipment (
    equipment_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    equipment_code VARCHAR(50) NOT NULL UNIQUE COMMENT 'Hospital asset tag e.g. EQ-VENT-01',
    serial_number VARCHAR(100) NOT NULL UNIQUE COMMENT 'OEM Serial Number',
    name VARCHAR(150) NOT NULL,
    category ENUM(
        'VENTILATOR',
        'INFUSION_PUMP',
        'UVC_DISINFECTION_ROBOT',
        'HEPA_MOBILE_FILTER',
        'DEFIBRILLATOR',
        'PATIENT_MONITOR',
        'SURGICAL_CAUTERY',
        'AUTOCLAVE'
    ) NOT NULL,
    location_name VARCHAR(200) NULL,
    current_ward_id INT NULL,
    current_room_id BIGINT NULL,
    qr_code_identifier VARCHAR(100) NOT NULL UNIQUE COMMENT 'Scannable equipment verification QR',
    status VARCHAR(50) NOT NULL DEFAULT 'AVAILABLE',
    operational_status ENUM(
        'AVAILABLE_STERILE',
        'IN_USE',
        'DIRTY_DECONTAMINATION_REQUIRED',
        'UNDER_MAINTENANCE',
        'CALIBRATION_OVERDUE',
        'DECOMMISSIONED'
    ) NOT NULL DEFAULT 'AVAILABLE_STERILE',
    purchase_date DATE NULL DEFAULT NULL,
    last_maintenance_date DATE NULL DEFAULT NULL,
    next_maintenance_due DATE NOT NULL,
    condition_status VARCHAR(50) NOT NULL DEFAULT 'GOOD',
    model_number VARCHAR(100) NULL,
    manufacturer VARCHAR(150) NULL,
    notes TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_equipment_ward FOREIGN KEY (current_ward_id) 
        REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_equipment_room FOREIGN KEY (current_room_id) 
        REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_equipment_code (equipment_code),
    INDEX idx_equipment_category (category),
    INDEX idx_equipment_status (operational_status),
    INDEX idx_equipment_next_maintenance (next_maintenance_due),
    INDEX idx_equipment_current_ward (current_ward_id),
    INDEX idx_equipment_current_room (current_room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Biomedical life-support and disinfection equipment inventory';

-- ============================================================================
-- 11. INVENTORY TABLE
-- Consumables, disinfectants, PPE, and hygiene supplies
-- ============================================================================
CREATE TABLE inventory (
    item_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    item_code VARCHAR(50) NOT NULL UNIQUE COMMENT 'Stock keeping unit e.g. INV-SAN-70-5L',
    item_name VARCHAR(150) NOT NULL,
    category ENUM(
        'HAND_HYGIENE',
        'SURFACE_DISINFECTANT',
        'PPE_KIT',
        'N95_RESPIRATOR',
        'NITRILE_GLOVES',
        'BIOHAZARD_LINER',
        'CLEANING_CHEMICAL',
        'STERILIZATION_WRAP'
    ) NOT NULL,
    ward_id INT NULL COMMENT 'NULL signifies Central Hospital Warehouse/Depot',
    current_stock INT NOT NULL DEFAULT 0,
    unit_of_measure VARCHAR(50) NOT NULL COMMENT 'Liters, Units, Boxes, Rolls',
    minimum_threshold INT NOT NULL DEFAULT 10 COMMENT 'Triggers reorder alert when stock falls below',
    reorder_quantity INT NOT NULL DEFAULT 50,
    status ENUM('ADEQUATE', 'LOW_STOCK', 'CRITICAL_DEPLETED', 'REORDER_PLACED') NOT NULL DEFAULT 'ADEQUATE',
    last_restocked_at TIMESTAMP NULL DEFAULT NULL,
    expiry_date DATE NULL,
    supplier_name VARCHAR(150) NULL,
    supplier_contact VARCHAR(100) NULL,
    batch_number VARCHAR(100) NULL,
    location_name VARCHAR(150) NULL DEFAULT 'Central Hospital Depot',
    notes TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_inventory_ward FOREIGN KEY (ward_id) 
        REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_inventory_item_code (item_code),
    INDEX idx_inventory_category (category),
    INDEX idx_inventory_ward_id (ward_id),
    INDEX idx_inventory_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Hygiene consumables and infection prevention stock levels';

-- ============================================================================
-- 12. TASKS TABLE
-- Operational task dispatching (cleaning, linen change, maintenance, waste)
-- ============================================================================
CREATE TABLE tasks (
    task_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_code VARCHAR(50) NOT NULL UNIQUE COMMENT 'Sequential task identifier e.g. TSK-20261018-001',
    task_type VARCHAR(50) NOT NULL,
    priority ENUM('ROUTINE', 'URGENT', 'STAT_EMERGENCY') NOT NULL DEFAULT 'ROUTINE',
    assigned_to_user_id BIGINT NULL COMMENT 'Staff member executing the task',
    assigned_by_user_id BIGINT NULL COMMENT 'Supervisor/Manager or system',
    target_ward_id INT NULL,
    target_room_id BIGINT NULL,
    target_bed_id BIGINT NULL,
    target_equipment_id BIGINT NULL,
    location_name VARCHAR(200) NULL,
    location_type VARCHAR(50) NULL DEFAULT 'ROOM',
    target_qr_code VARCHAR(100) NULL,
    assigned_staff_name VARCHAR(150) NULL,
    completed_by_staff_name VARCHAR(150) NULL,
    verified_by_staff_name VARCHAR(150) NULL,
    scheduled_start_time DATETIME NOT NULL,
    deadline_at DATETIME NULL DEFAULT NULL,
    actual_start_time DATETIME NULL DEFAULT NULL,
    actual_end_time DATETIME NULL DEFAULT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    special_instructions TEXT NULL,
    notes TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_tasks_assigned_to FOREIGN KEY (assigned_to_user_id) 
        REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_tasks_assigned_by FOREIGN KEY (assigned_by_user_id) 
        REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_tasks_ward FOREIGN KEY (target_ward_id) 
        REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_tasks_room FOREIGN KEY (target_room_id) 
        REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_tasks_bed FOREIGN KEY (target_bed_id) 
        REFERENCES beds (bed_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_tasks_equipment FOREIGN KEY (target_equipment_id) 
        REFERENCES equipment (equipment_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_task_code (task_code),
    INDEX idx_task_type (task_type),
    INDEX idx_task_priority (priority),
    INDEX idx_task_status (status),
    INDEX idx_task_assigned_to (assigned_to_user_id),
    INDEX idx_task_target_room (target_room_id),
    INDEX idx_task_target_ward (target_ward_id),
    INDEX idx_task_scheduled_start (scheduled_start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Hospital hygiene and operational task assignments';

-- ============================================================================
-- 13. CLEANING_LOGS TABLE
-- Digital record of performed sanitation activities with QR verification
-- ============================================================================
CREATE TABLE cleaning_logs (
    cleaning_log_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id BIGINT NULL,
    room_id BIGINT NULL,
    bed_id BIGINT NULL,
    performed_by_user_id BIGINT NULL,
    verified_by_user_id BIGINT NULL COMMENT 'Supervisor verification',
    location_name VARCHAR(200) NULL,
    location_type VARCHAR(50) NULL DEFAULT 'ROOM',
    performed_by_staff_name VARCHAR(150) NULL,
    verified_by_staff_name VARCHAR(150) NULL,
    cleaning_method ENUM(
        'SURFACE_CHEMICAL_WIPE',
        'TERMINAL_DECONTAMINATION',
        'UVC_IRRADIATION',
        'HYDROGEN_PEROXIDE_FOG',
        'STEAM_STERILIZATION'
    ) NOT NULL,
    disinfectant_used VARCHAR(150) NULL,
    qr_scanned_token VARCHAR(100) NOT NULL COMMENT 'Verification token scanned from physical room/bed QR',
    hygiene_score_post_clean DECIMAL(5,2) NULL COMMENT 'Microbial or checklist score after cleaning',
    status VARCHAR(50) NOT NULL DEFAULT 'COMPLETED',
    notes TEXT NULL,
    started_at DATETIME NULL,
    completed_at DATETIME NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cleaning_logs_task FOREIGN KEY (task_id) 
        REFERENCES tasks (task_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_cleaning_logs_room FOREIGN KEY (room_id) 
        REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_cleaning_logs_bed FOREIGN KEY (bed_id) 
        REFERENCES beds (bed_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_cleaning_logs_performer FOREIGN KEY (performed_by_user_id) 
        REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_cleaning_logs_verifier FOREIGN KEY (verified_by_user_id) 
        REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_cleaning_logs_task (task_id),
    INDEX idx_cleaning_logs_room (room_id),
    INDEX idx_cleaning_logs_bed (bed_id),
    INDEX idx_cleaning_logs_performer (performed_by_user_id),
    INDEX idx_cleaning_logs_status (status),
    INDEX idx_cleaning_logs_completed_at (completed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Audited sanitization and terminal cleaning execution logs';

-- ============================================================================
-- 14. MAINTENANCE_LOGS TABLE
-- Equipment preventive maintenance, repairs, and calibration records
-- ============================================================================
CREATE TABLE maintenance_logs (
    maintenance_log_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id BIGINT NULL,
    equipment_id BIGINT NOT NULL,
    performed_by_user_id BIGINT NULL,
    performed_by_staff_name VARCHAR(150) NULL,
    maintenance_type ENUM(
        'PREVENTIVE_PLANNED',
        'CORRECTIVE_BREAKDOWN',
        'CALIBRATION',
        'HEPA_FILTER_REPLACEMENT',
        'SAFETY_ELECTRICAL_INSPECTION'
    ) NOT NULL,
    parts_replaced TEXT NULL,
    cost DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    status VARCHAR(50) NOT NULL DEFAULT 'SUCCESSFUL_PASSED',
    next_scheduled_date DATE NOT NULL,
    remarks TEXT NULL,
    performed_at DATETIME NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_maintenance_logs_task FOREIGN KEY (task_id) 
        REFERENCES tasks (task_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_maintenance_logs_equipment FOREIGN KEY (equipment_id) 
        REFERENCES equipment (equipment_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_maintenance_logs_performer FOREIGN KEY (performed_by_user_id) 
        REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_maint_equipment (equipment_id),
    INDEX idx_maint_performer (performed_by_user_id),
    INDEX idx_maint_type (maintenance_type),
    INDEX idx_maint_status (status),
    INDEX idx_maint_performed_at (performed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Biomedical maintenance and calibration records';

-- ============================================================================
-- 15. WASTE_LOGS TABLE
-- Biomedical and hazardous waste disposal logs (Weight, category, manifest)
-- ============================================================================
CREATE TABLE waste_logs (
    waste_log_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id BIGINT NULL,
    ward_id INT NOT NULL,
    room_id BIGINT NULL,
    collected_by_user_id BIGINT NULL,
    waste_bin_id BIGINT NULL,
    manifest_number VARCHAR(80) NULL,
    responsible_staff_name VARCHAR(150) NULL,
    workflow_status VARCHAR(40) NULL DEFAULT 'COLLECTED',
    segregation_verified TINYINT(1) NULL DEFAULT 1,
    disposed_at DATETIME NULL,
    notes TEXT NULL,
    waste_category ENUM(
        'YELLOW_INFECTIOUS',
        'RED_SHARPS_PLASTICS',
        'BLUE_GLASSWARE_METALLIC',
        'BLACK_GENERAL_NONHAZARDOUS',
        'PURPLE_CYTOTOXIC'
    ) NOT NULL,
    container_barcode_or_rfid VARCHAR(100) NOT NULL COMMENT 'Scanned bag/bin barcode',
    weight_kg DECIMAL(6,2) NOT NULL COMMENT 'Measured load cell weight in kilograms',
    fill_percentage INT NOT NULL COMMENT 'Optical bin level (0-100)',
    disposal_destination VARCHAR(150) NOT NULL COMMENT 'e.g. Central Autoclave, Authorized CBWTF Facility',
    hazard_status ENUM(
        'CONTAINED_SEALED',
        'SPILL_INCIDENT',
        'TRANSFER_COMPLETED',
        'INCINERATED'
    ) NOT NULL DEFAULT 'CONTAINED_SEALED',
    collected_at DATETIME NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_waste_logs_task FOREIGN KEY (task_id) 
        REFERENCES tasks (task_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_waste_logs_ward FOREIGN KEY (ward_id) 
        REFERENCES wards (ward_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_waste_logs_room FOREIGN KEY (room_id) 
        REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_waste_logs_collector FOREIGN KEY (collected_by_user_id) 
        REFERENCES users (user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    INDEX idx_waste_ward (ward_id),
    INDEX idx_waste_room (room_id),
    INDEX idx_waste_category (waste_category),
    INDEX idx_waste_collector (collected_by_user_id),
    INDEX idx_waste_hazard_status (hazard_status),
    INDEX idx_waste_collected_at (collected_at),
    INDEX idx_waste_bin (waste_bin_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Biomedical hazardous waste collection manifests';

-- ============================================================================
-- 16. AUDIT_LOGS TABLE
-- Immutable security and compliance trail (Who, What, Where, When, Old/New)
-- ============================================================================
CREATE TABLE audit_logs (
    audit_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NULL COMMENT 'NULL indicates automated system/IoT event',
    actor_name VARCHAR(150) NULL,
    action_type VARCHAR(100) NOT NULL COMMENT 'e.g. USER_LOGIN, TASK_COMPLETED, ROOM_STATUS_CHANGED',
    entity_type VARCHAR(50) NOT NULL COMMENT 'e.g. ROOM, BED, TASK, EQUIPMENT, INVENTORY, WASTE',
    entity_id VARCHAR(100) NOT NULL COMMENT 'Primary key of the affected entity',
    ip_address VARCHAR(45) NULL COMMENT 'IPv4 or IPv6 network address',
    user_agent VARCHAR(255) NULL,
    old_values JSON NULL COMMENT 'Previous state snapshot in JSON format',
    new_values JSON NULL COMMENT 'Updated state snapshot in JSON format',
    description VARCHAR(500) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_logs_user FOREIGN KEY (user_id) 
        REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_audit_user (user_id),
    INDEX idx_audit_action (action_type),
    INDEX idx_audit_entity (entity_type, entity_id),
    INDEX idx_audit_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='Immutable regulatory and compliance audit trail';

-- ============================================================================
-- 17. MAINTENANCE_REQUESTS TABLE
-- Equipment fault reports, work orders, scheduling, and downtime tracking
-- ============================================================================
CREATE TABLE maintenance_requests (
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
    CONSTRAINT fk_maint_req_assignee FOREIGN KEY (assigned_to_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_maint_req_status (status),
    INDEX idx_maint_req_priority (priority),
    INDEX idx_maint_req_equipment (equipment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 18. INVENTORY_TRANSACTIONS TABLE
-- Full stock-in, stock-out, consumption, and expiry adjustment ledger
-- ============================================================================
CREATE TABLE inventory_transactions (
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
    CONSTRAINT fk_inv_tx_user FOREIGN KEY (performed_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_inv_tx_item (item_id),
    INDEX idx_inv_tx_type (transaction_type),
    INDEX idx_inv_tx_time (transaction_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 19. WASTE_CATEGORY_CONFIGS TABLE
-- Configurable hospital biomedical waste compliance classifications
-- ============================================================================
CREATE TABLE waste_category_configs (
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

-- ============================================================================
-- 20. WASTE_BINS TABLE
-- Trackable smart biomedical waste receptacles linked to QR codes
-- ============================================================================
CREATE TABLE waste_bins (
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
    CONSTRAINT fk_waste_bin_room FOREIGN KEY (room_id) REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_waste_bin_qr (qr_code_identifier),
    INDEX idx_waste_bin_ward (ward_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 21. CLEANING_CHECKLISTS TABLE
-- Structured step-by-step cleaning verification checklists
-- ============================================================================
CREATE TABLE cleaning_checklists (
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
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_chk_task FOREIGN KEY (task_id) REFERENCES tasks (task_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_chk_log FOREIGN KEY (cleaning_log_id) REFERENCES cleaning_logs (cleaning_log_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_chk_room FOREIGN KEY (room_id) REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_chk_verifier FOREIGN KEY (verified_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_chk_task (task_id),
    INDEX idx_chk_room (room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 22. CLEANING_SCHEDULES TABLE
-- Recurring routine and deep-cleaning cadence schedules
-- ============================================================================
CREATE TABLE cleaning_schedules (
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
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_cln_sch_room FOREIGN KEY (room_id) REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_cln_sch_ward FOREIGN KEY (ward_id) REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_cln_sch_staff FOREIGN KEY (assigned_staff_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_cln_sch_due (next_due_at),
    INDEX idx_cln_sch_ward (ward_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 23. QR_SCAN_LOGS TABLE
-- Persistent audit log of every physical QR lookup and scan workflow action
-- ============================================================================
CREATE TABLE qr_scan_logs (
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
    scanned_at DATETIME NOT NULL,
    CONSTRAINT fk_qr_scan_user FOREIGN KEY (scanned_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_qr_scan_code (qr_code_identifier),
    INDEX idx_qr_scan_time (scanned_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 24. ROOM_READINESS_LOGS TABLE
-- Computed room readiness snapshots and blocker compliance diagnostics
-- ============================================================================
CREATE TABLE room_readiness_logs (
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
    evaluated_at DATETIME NOT NULL,
    CONSTRAINT fk_readiness_room FOREIGN KEY (room_id) REFERENCES rooms (room_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_readiness_ward FOREIGN KEY (ward_id) REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_readiness_user FOREIGN KEY (evaluated_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_readiness_room (room_id),
    INDEX idx_readiness_time (evaluated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 25. WARD_HYGIENE_LOGS TABLE
-- Historical ward hygiene score trends derived from live DB records
-- ============================================================================
CREATE TABLE ward_hygiene_logs (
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
    recorded_at DATETIME NOT NULL,
    CONSTRAINT fk_ward_hyg_ward FOREIGN KEY (ward_id) REFERENCES wards (ward_id) ON DELETE CASCADE ON UPDATE CASCADE,
    INDEX idx_ward_hyg_ward (ward_id),
    INDEX idx_ward_hyg_time (recorded_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 26. SYSTEM_ALERTS TABLE
-- Smart operational alerts with severity, lifecycle status & acknowledgement
-- ============================================================================
CREATE TABLE system_alerts (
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
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_sys_alert_ward FOREIGN KEY (ward_id) REFERENCES wards (ward_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_sys_alert_room FOREIGN KEY (room_id) REFERENCES rooms (room_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_sys_alert_ack_user FOREIGN KEY (acknowledged_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_sys_alert_res_user FOREIGN KEY (resolved_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_sys_alert_status (status),
    INDEX idx_sys_alert_severity (severity),
    INDEX idx_sys_alert_type (alert_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 27. HOSPITAL_SETTINGS TABLE
-- System thresholds, notification preferences, and compliance settings
-- ============================================================================
CREATE TABLE hospital_settings (
    setting_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    setting_key VARCHAR(100) NOT NULL UNIQUE,
    setting_value TEXT NOT NULL,
    category VARCHAR(50) NOT NULL DEFAULT 'GENERAL',
    description VARCHAR(255) NULL,
    updated_by_user_id BIGINT NULL,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_settings_user FOREIGN KEY (updated_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 28. ML_PREDICTIONS TABLE
-- Persisted outputs from Python FastAPI Scikit-learn predictive models
-- ============================================================================
CREATE TABLE ml_predictions (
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
    generated_at DATETIME NOT NULL,
    CONSTRAINT fk_ml_pred_user FOREIGN KEY (generated_by_user_id) REFERENCES users (user_id) ON DELETE SET NULL ON UPDATE CASCADE,
    INDEX idx_ml_pred_type (prediction_type),
    INDEX idx_ml_pred_time (generated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- INITIAL SEED DATA
-- Default roles, administrator, facility hierarchy, and baseline resources
-- ============================================================================

-- Roles
INSERT INTO roles (role_code, role_name, description) VALUES
('ADMIN', 'System Administrator', 'Full system access and facility configuration'),
('HOSPITAL_MANAGER', 'Hospital Operational Manager', 'Dashboard, analytics, ward overview, and reporting'),
('CLEANING_STAFF', 'Hygiene & Cleaning Staff', 'Cleaning task execution, QR scanning, and linen change'),
('MAINTENANCE_STAFF', 'Biomedical Maintenance Engineer', 'Equipment servicing, calibration, and repair logging'),
('STORE_MANAGER', 'Inventory Store Manager', 'Consumables, PPE, and chemical inventory logistics'),
('AUDITOR', 'Infection Control Auditor', 'Compliance auditing and regulatory report review'),
('HYGIENE_SUPERVISOR', 'Hygiene & Environmental Supervisor', 'Cleaning verification, checklists, ward hygiene and readiness governance');

-- Default Administrative & Operational Users
INSERT INTO users (employee_id, role_id, first_name, last_name, email, password_hash, department, status) VALUES
('EMP-ADM-001', 1, 'Preethi', 'R', 'admin@hospital-intelligence.org', '$2b$12$e80yqVb0vTKnJ0Wn.j1P0eX.P6y9sD9cM1b9yG6mB0s3a1b2c3d4e', 'Hospital Administration', 'ACTIVE'),
('EMP-MGR-002', 2, 'Karthik', 'S', 'karthik.mgr@hospital-intelligence.org', '$2b$12$e80yqVb0vTKnJ0Wn.j1P0eX.P6y9sD9cM1b9yG6mB0s3a1b2c3d4e', 'Operational Management', 'ACTIVE'),
('EMP-CLN-003', 3, 'Ravi', 'Kumar', 'ravi.clean@hospital-intelligence.org', '$2b$12$e80yqVb0vTKnJ0Wn.j1P0eX.P6y9sD9cM1b9yG6mB0s3a1b2c3d4e', 'Housekeeping & Hygiene', 'ACTIVE'),
('EMP-BIO-004', 4, 'Ananya', 'Menon', 'ananya.bio@hospital-intelligence.org', '$2b$12$e80yqVb0vTKnJ0Wn.j1P0eX.P6y9sD9cM1b9yG6mB0s3a1b2c3d4e', 'Biomedical Engineering', 'ACTIVE'),
('EMP-STR-005', 5, 'Manikandan', 'N', 'mani.store@hospital-intelligence.org', '$2b$12$e80yqVb0vTKnJ0Wn.j1P0eX.P6y9sD9cM1b9yG6mB0s3a1b2c3d4e', 'Central Depot & Stores', 'ACTIVE'),
('EMP-AUD-006', 6, 'Dr. Sarah', 'Venkatesh', 'sarah.audit@hospital-intelligence.org', '$2b$12$e80yqVb0vTKnJ0Wn.j1P0eX.P6y9sD9cM1b9yG6mB0s3a1b2c3d4e', 'Infection Control Unit', 'ACTIVE');

-- Hospital Entity
INSERT INTO hospitals (hospital_code, name, license_number, address_line1, city, state, postal_code, country, contact_email, contact_phone) VALUES
('HOSP-METRO-01', 'Smart Hospital Medical Center & Research Institute', 'LIC-MED-2026-8849', '100 Healthcare Boulevard, Tech City', 'Chennai', 'Tamil Nadu', '600001', 'India', 'info@hospital-intelligence.org', '+91-44-2819-0000');

-- Building
INSERT INTO buildings (hospital_id, building_code, name, total_floors, status) VALUES
(1, 'BLD-MAIN', 'Surgical & Critical Care Tower', 5, 'ACTIVE');

-- Floors
INSERT INTO floors (building_id, floor_number, floor_code, floor_name, status) VALUES
(1, 0, 'FLR-G', 'Ground Floor - Emergency & Trauma Center', 'ACTIVE'),
(1, 1, 'FLR-01', 'First Floor - Pathology & Diagnostic Labs', 'ACTIVE'),
(1, 2, 'FLR-02', 'Second Floor - Operating Theatre Complex', 'ACTIVE'),
(1, 3, 'FLR-03', 'Third Floor - Intensive Care Units (ICU & NICU)', 'ACTIVE'),
(1, 4, 'FLR-04', 'Fourth Floor - Inpatient Medical Wards', 'ACTIVE');

-- Wards
INSERT INTO wards (floor_id, ward_code, name, ward_type, hygiene_target_score, current_hygiene_score, status) VALUES
(3, 'WRD-OT-CMPLX', 'Operating Theatre Complex (OT 1 & 2)', 'OPERATION_THEATRE', 99.00, 98.40, 'ACTIVE'),
(4, 'WRD-ICU-W1', 'Intensive Care Unit (Wings A & B)', 'ICU', 95.00, 92.60, 'ACTIVE'),
(1, 'WRD-ER-TRAUMA', 'Emergency & Acute Trauma Bay', 'EMERGENCY_TRAUMA', 90.00, 84.10, 'ACTIVE'),
(4, 'WRD-NICU-01', 'Neonatal Intensive Care Unit (NICU)', 'NICU', 98.00, 97.80, 'ACTIVE'),
(5, 'WRD-MED-3A', 'Inpatient Medical Ward 3A', 'GENERAL_WARD', 92.00, 88.50, 'ACTIVE');

-- Sample Rooms
INSERT INTO rooms (ward_id, room_number, room_type, qr_code_identifier, airflow_type, readiness_status) VALUES
(1, 'OT-SUITE-1', 'SURGICAL_SUITE', 'QR-RM-OT-S1-9F83A', 'POSITIVE_PRESSURE', 'READY_FOR_USE'),
(1, 'OT-SUITE-2', 'SURGICAL_SUITE', 'QR-RM-OT-S2-88B1C', 'POSITIVE_PRESSURE', 'READY_FOR_USE'),
(2, 'ICU-BAY-01', 'PATIENT_ROOM', 'QR-RM-ICU-B1-77C2D', 'NEGATIVE_PRESSURE', 'OCCUPIED'),
(2, 'ICU-ISO-101', 'ISOLATION_ROOM', 'QR-RM-ICU-ISO1-33F4A', 'NEGATIVE_PRESSURE', 'READY_FOR_USE'),
(3, 'ER-RESUS-01', 'PATIENT_ROOM', 'QR-RM-ER-R1-44E2B', 'STANDARD_LAMINAR', 'OCCUPIED');

-- Sample Beds
INSERT INTO beds (room_id, bed_number, qr_code_identifier, bed_type, operational_status) VALUES
(3, 'BED-ICU-01A', 'QR-BED-ICU01A-K782', 'ICU_ELECTRIC', 'OCCUPIED'),
(3, 'BED-ICU-01B', 'QR-BED-ICU01B-P994', 'ICU_ELECTRIC', 'VACANT_CLEAN'),
(4, 'BED-ISO-101A', 'QR-BED-ISO101A-M112', 'ISOLATION_NEGATIVE', 'VACANT_CLEAN');

-- Sample Linen Assets
INSERT INTO linen (linen_code, rfid_tag_or_barcode, linen_type, status, current_location, assigned_bed_id, assigned_ward_id, wash_cycle_count, lifecycle_wash_count, max_wash_cycles, max_recommended_wash_cycles, issue_date, damage_status, hygiene_state) VALUES
('LN-ICU-001', 'RFID-LN-883921', 'BEDSHEET_ICU', 'IN_USE', 'ICU Bay 01 Bed A', 1, 2, 14, 14, 60, 60, '2026-10-18', 'NONE', 'IN_USE'),
('LN-ICU-002', 'RFID-LN-883922', 'BEDSHEET_ICU', 'CLEAN', 'Central Linen Storage', 2, 2, 8, 8, 60, 60, '2026-10-18', 'NONE', 'CLEAN_STERILIZED'),
('LN-OT-003', 'RFID-LN-883923', 'SURGICAL_DRAPE', 'CLEAN', 'Operating Theatre Complex', NULL, 1, 4, 4, 60, 60, '2026-10-18', 'NONE', 'CLEAN_STERILIZED');

-- Sample Equipment Fleet
INSERT INTO equipment (equipment_code, serial_number, name, category, current_ward_id, current_room_id, qr_code_identifier, operational_status, next_maintenance_due) VALUES
('EQ-VENT-01', 'SN-HAM-C6-9921', 'Hamilton C6 Intensive Care Ventilator', 'VENTILATOR', 2, 3, 'QR-EQ-VENT01-A482', 'IN_USE', '2026-12-15'),
('EQ-UVC-01', 'SN-STER-BOT-004', 'SterilaTech Pulsed Xenon UV-C Robot', 'UVC_DISINFECTION_ROBOT', 1, 1, 'QR-EQ-UVC01-C918', 'AVAILABLE_STERILE', '2026-11-30'),
('EQ-HEPA-01', 'SN-MOB-H14-118', 'Mobile HEPA H14 Air Scrubber Unit', 'HEPA_MOBILE_FILTER', 2, 4, 'QR-EQ-HEPA01-D339', 'AVAILABLE_STERILE', '2027-01-15');

-- Sample Inventory Items
INSERT INTO inventory (item_code, item_name, category, ward_id, current_stock, unit_of_measure, minimum_threshold, reorder_quantity, status) VALUES
('INV-SAN-70-5L', 'Hospital-Grade 70% Isopropanol Hand Rub (5L)', 'HAND_HYGIENE', NULL, 480, 'Liters', 100, 300, 'ADEQUATE'),
('INV-PPE-KITA', 'Full-Body Certified Viral Barrier PPE Kit', 'PPE_KIT', NULL, 1450, 'Sets', 300, 1000, 'ADEQUATE'),
('INV-N95-SURG', 'N95 NIOSH Certified Fluid Resistant Respirator', 'N95_RESPIRATOR', NULL, 2800, 'Units', 500, 2000, 'ADEQUATE'),
('INV-BIN-YEL', 'Heavy-Duty Infectious Biohazard Liners (Yellow)', 'BIOHAZARD_LINER', NULL, 650, 'Rolls', 100, 500, 'ADEQUATE');

-- Sample Tasks
INSERT INTO tasks (task_code, task_type, priority, assigned_to_user_id, assigned_by_user_id, target_ward_id, target_room_id, scheduled_start_time, status) VALUES
('TSK-CLN-001', 'TERMINAL_ROOM_CLEAN', 'URGENT', 3, 2, 1, 1, '2026-10-18 20:30:00', 'IN_PROGRESS'),
('TSK-UVC-002', 'UVC_STERILIZATION_CYCLE', 'ROUTINE', 3, 2, 1, 2, '2026-10-18 21:00:00', 'ASSIGNED');
