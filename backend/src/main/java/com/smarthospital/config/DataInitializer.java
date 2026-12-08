package com.smarthospital.config;

import com.smarthospital.model.*;
import com.smarthospital.model.enums.*;
import com.smarthospital.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final HospitalRepository hospitalRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final WardRepository wardRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final LinenRepository linenRepository;
    private final LinenHistoryRepository linenHistoryRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentHistoryRepository equipmentHistoryRepository;
    private final MaintenanceLogRepository maintenanceLogRepository;
    private final TaskRepository taskRepository;
    private final CleaningLogRepository cleaningLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final DataSource dataSource;

    public DataInitializer(RoleRepository roleRepository,
                           UserRepository userRepository,
                           HospitalRepository hospitalRepository,
                           BuildingRepository buildingRepository,
                           FloorRepository floorRepository,
                           WardRepository wardRepository,
                           RoomRepository roomRepository,
                           BedRepository bedRepository,
                           LinenRepository linenRepository,
                           LinenHistoryRepository linenHistoryRepository,
                           EquipmentRepository equipmentRepository,
                           EquipmentHistoryRepository equipmentHistoryRepository,
                           MaintenanceLogRepository maintenanceLogRepository,
                           TaskRepository taskRepository,
                           CleaningLogRepository cleaningLogRepository,
                           PasswordEncoder passwordEncoder,
                           DataSource dataSource) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.hospitalRepository = hospitalRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.wardRepository = wardRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.linenRepository = linenRepository;
        this.linenHistoryRepository = linenHistoryRepository;
        this.equipmentRepository = equipmentRepository;
        this.equipmentHistoryRepository = equipmentHistoryRepository;
        this.maintenanceLogRepository = maintenanceLogRepository;
        this.taskRepository = taskRepository;
        this.cleaningLogRepository = cleaningLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.dataSource = dataSource;
    }

    @Override
    @Transactional
    public void run(String... args) {
        fixLinenTypeColumn();
        fixTaskTypeColumn();
        fixCleaningLogsColumns();
        fixEquipmentColumns();
        initializeRoles();
        initializeDefaultAdmin();
        initializeStructureAndBeds();
        initializeLinenItems();
        initializeEquipment();
        initializeCleaningTasks();
    }

    private void fixEquipmentColumns() {
        String[] alterStatements = {
                "ALTER TABLE equipment ALTER COLUMN status VARCHAR(50)",
                "ALTER TABLE equipment ALTER COLUMN condition_status VARCHAR(50)",
                "ALTER TABLE equipment ALTER COLUMN location_name VARCHAR(200)",
                "ALTER TABLE maintenance_logs ALTER COLUMN performed_by_user_id DROP NOT NULL",
                "ALTER TABLE maintenance_logs ALTER COLUMN performed_by_user_id NULL"
        };
        for (String sql : alterStatements) {
            try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute(sql);
            } catch (Exception ignored) {
            }
        }
    }

    private void fixLinenTypeColumn() {
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE linen ALTER COLUMN linen_type VARCHAR(50)");
            logger.info("Ensured linen.linen_type column is VARCHAR(50)");
        } catch (Exception e1) {
            try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE linen MODIFY COLUMN linen_type VARCHAR(50) NOT NULL");
                logger.info("Ensured linen.linen_type column is VARCHAR(50) (MySQL syntax)");
            } catch (Exception e2) {
                logger.debug("Linen type column alter info: {}", e2.getMessage());
            }
        }
    }

    private void fixTaskTypeColumn() {
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE tasks ALTER COLUMN task_type VARCHAR(50)");
            logger.info("Ensured tasks.task_type column is VARCHAR(50)");
        } catch (Exception e1) {
            try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE tasks MODIFY COLUMN task_type VARCHAR(50) NOT NULL");
                logger.info("Ensured tasks.task_type column is VARCHAR(50) (MySQL syntax)");
            } catch (Exception e2) {
                logger.debug("Task type column alter info: {}", e2.getMessage());
            }
        }
    }

    private void fixCleaningLogsColumns() {
        try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE cleaning_logs ALTER COLUMN room_id DROP NOT NULL");
            logger.info("Ensured cleaning_logs.room_id column is nullable (H2 DROP NOT NULL)");
        } catch (Exception ignored) {
            try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE cleaning_logs ALTER COLUMN room_id NULL");
                logger.info("Ensured cleaning_logs.room_id column is nullable (H2 ALTER COLUMN NULL)");
            } catch (Exception ignored2) {
                try (Connection conn = dataSource.getConnection(); Statement stmt = conn.createStatement()) {
                    stmt.execute("ALTER TABLE cleaning_logs MODIFY COLUMN room_id BIGINT NULL");
                    logger.info("Ensured cleaning_logs.room_id column is nullable (MySQL MODIFY)");
                } catch (Exception e) {
                    logger.debug("Cleaning logs room column alter info: {}", e.getMessage());
                }
            }
        }
    }

    private void initializeRoles() {
        for (RoleCode roleCode : RoleCode.values()) {
            if (roleRepository.findByRoleCode(roleCode).isEmpty()) {
                String roleName = roleCode.name().replace('_', ' ');
                String description = "Hospital system role for " + roleName;
                Role role = new Role(roleCode, roleName, description);
                roleRepository.save(role);
                logger.info("Initialized system role: {}", roleCode);
            }
        }
    }

    private void initializeDefaultAdmin() {
        createSeedUser("EMP-ADM-001", "admin@hospital.com", "Admin@123456",
                "Hospital", "Administrator", "Executive & IT Administration", "+1-555-0100", RoleCode.ADMIN);
        createSeedUser("EMP-MGR-002", "manager@hospital.com", "Manager@123456",
                "Karthik", "Subramanian", "Operational Management", "+91-44-2819-0102", RoleCode.HOSPITAL_MANAGER);
        createSeedUser("EMP-CLN-003", "cleaner@hospital.com", "Cleaner@123456",
                "Ravi", "Kumar", "Housekeeping & Hygiene", "+91-44-2819-0103", RoleCode.CLEANING_STAFF);
        createSeedUser("EMP-MNT-004", "maintenance@hospital.com", "Maint@123456",
                "Ananya", "Menon", "Biomedical Engineering", "+91-44-2819-0104", RoleCode.MAINTENANCE_STAFF);
        createSeedUser("EMP-STR-005", "store@hospital.com", "Store@123456",
                "Manikandan", "N", "Central Depot & Stores", "+91-44-2819-0105", RoleCode.STORE_MANAGER);
        createSeedUser("EMP-AUD-006", "auditor@hospital.com", "Auditor@123456",
                "Dr. Sarah", "Venkatesh", "Infection Control Unit", "+91-44-2819-0106", RoleCode.AUDITOR);
    }

    private void createSeedUser(String empId, String email, String rawPass, String first, String last,
                                String dept, String phone, RoleCode roleCode) {
        if (userRepository.findByEmail(email).isEmpty() && userRepository.findByEmployeeId(empId).isEmpty()) {
            Role role = roleRepository.findByRoleCode(roleCode).orElseGet(() ->
                    roleRepository.save(new Role(roleCode, roleCode.name().replace('_', ' '), "Hospital system role for " + roleCode)));
            User u = new User();
            u.setEmployeeId(empId);
            u.setEmail(email);
            u.setPasswordHash(passwordEncoder.encode(rawPass));
            u.setFirstName(first);
            u.setLastName(last);
            u.setDepartment(dept);
            u.setPhoneNumber(phone);
            u.setRole(role);
            u.setStatus(UserStatus.ACTIVE);
            userRepository.save(u);
            logger.info("Initialized default user: {} ({})", email, roleCode);
        }
    }

    private void initializeStructureAndBeds() {
        // Seed complete baseline Hospital -> Building -> Floor -> Ward -> Room -> Bed if empty
        if (hospitalRepository.count() == 0) {
            Hospital hosp = new Hospital();
            hosp.setHospitalCode("HOSP-METRO-01");
            hosp.setName("Smart Hospital Medical Center & Research Institute");
            hosp.setLicenseNumber("LIC-MED-2026-8849");
            hosp.setAddressLine1("100 Healthcare Boulevard, Tech City");
            hosp.setCity("Chennai");
            hosp.setState("Tamil Nadu");
            hosp.setPostalCode("600001");
            hosp.setCountry("India");
            hosp.setContactEmail("info@hospital-intelligence.org");
            hosp.setContactPhone("+91-44-2819-0000");
            hosp.setStatus("ACTIVE");
            hosp = hospitalRepository.save(hosp);

            Building bld = new Building();
            bld.setHospital(hosp);
            bld.setBuildingCode("BLD-MAIN");
            bld.setName("Surgical & Critical Care Tower");
            bld.setTotalFloors(5);
            bld.setStatus("ACTIVE");
            bld = buildingRepository.save(bld);

            Floor flrG = saveFloor(bld, 0, "FLR-G", "Ground Floor - Emergency & Trauma Center");
            saveFloor(bld, 1, "FLR-01", "First Floor - Pathology & Diagnostic Labs");
            Floor flr2 = saveFloor(bld, 2, "FLR-02", "Second Floor - Operating Theatre Complex");
            Floor flr3 = saveFloor(bld, 3, "FLR-03", "Third Floor - Intensive Care Units (ICU & NICU)");
            Floor flr4 = saveFloor(bld, 4, "FLR-04", "Fourth Floor - Inpatient Medical Wards");

            Ward otWard = saveWard(flr2, "WRD-OT-CMPLX", "Operating Theatre Complex (OT 1 & 2)", WardType.OPERATION_THEATRE, "99.00", "98.40");
            Ward icuWard = saveWard(flr3, "WRD-ICU-W1", "Intensive Care Unit (Wings A & B)", WardType.ICU, "95.00", "92.60");
            Ward erWard = saveWard(flrG, "WRD-ER-TRAUMA", "Emergency & Acute Trauma Bay", WardType.EMERGENCY_TRAUMA, "90.00", "84.10");
            Ward nicuWard = saveWard(flr3, "WRD-NICU-01", "Neonatal Intensive Care Unit (NICU)", WardType.NICU, "98.00", "97.80");
            Ward medWard = saveWard(flr4, "WRD-MED-3A", "Inpatient Medical Ward 3A", WardType.GENERAL_WARD, "92.00", "88.50");

            Room ot1 = saveRoom(otWard, "OT-SUITE-1", RoomType.SURGICAL_SUITE, "QR-RM-OT-S1-9F83A", AirflowType.POSITIVE_PRESSURE, ReadinessStatus.READY_FOR_USE);
            saveRoom(otWard, "OT-SUITE-2", RoomType.SURGICAL_SUITE, "QR-RM-OT-S2-88B1C", AirflowType.POSITIVE_PRESSURE, ReadinessStatus.READY_FOR_USE);
            Room icuBay = saveRoom(icuWard, "ICU-BAY-01", RoomType.PATIENT_ROOM, "QR-RM-ICU-B1-77C2D", AirflowType.NEGATIVE_PRESSURE, ReadinessStatus.OCCUPIED);
            Room icuIso = saveRoom(icuWard, "ICU-ISO-101", RoomType.ISOLATION_ROOM, "QR-RM-ICU-ISO1-33F4A", AirflowType.NEGATIVE_PRESSURE, ReadinessStatus.READY_FOR_USE);
            saveRoom(erWard, "ER-RESUS-01", RoomType.PATIENT_ROOM, "QR-RM-ER-R1-44E2B", AirflowType.STANDARD_LAMINAR, ReadinessStatus.OCCUPIED);
            saveRoom(nicuWard, "NICU-POD-01", RoomType.PATIENT_ROOM, "QR-RM-NICU-P1-55D9E", AirflowType.POSITIVE_PRESSURE, ReadinessStatus.READY_FOR_USE);
            Room room305 = saveRoom(icuWard, "305", RoomType.ISOLATION_ROOM, "ROOM-305", AirflowType.NEGATIVE_PRESSURE, ReadinessStatus.READY_FOR_USE);
            Room room204 = saveRoom(medWard, "204", RoomType.PATIENT_ROOM, "ROOM-204", AirflowType.STANDARD_LAMINAR, ReadinessStatus.READY_FOR_USE);

            saveBed(icuBay, "BED-ICU-01A", "QR-BED-ICU01A-K782", BedType.ICU_ELECTRIC, OperationalStatus.OCCUPIED);
            saveBed(icuBay, "BED-ICU-01B", "QR-BED-ICU01B-P994", BedType.ICU_ELECTRIC, OperationalStatus.VACANT_CLEAN);
            saveBed(icuIso, "BED-ISO-101A", "QR-BED-ISO101A-M112", BedType.ISOLATION_NEGATIVE, OperationalStatus.VACANT_CLEAN);
            saveBed(room305, "ICU-BED-305A", "ICU-BED-305A", BedType.ICU_ELECTRIC, OperationalStatus.VACANT_CLEAN);
            saveBed(room305, "ICU-BED-305B", "ICU-BED-305B", BedType.ISOLATION_NEGATIVE, OperationalStatus.OCCUPIED);
            saveBed(room204, "204", "BED-204", BedType.STANDARD_INPATIENT, OperationalStatus.VACANT_CLEAN);
            logger.info("Initialized baseline hospital hierarchy: 1 hospital, 1 building, 5 floors, 5 wards, 8 rooms, 6 beds");
            return;
        }

        // Legacy fallback if rooms exist without ROOM-204 / BED-204
        if (roomRepository.findByQrCodeIdentifier("ROOM-204").isEmpty()) {
            Ward ward = wardRepository.findAll().stream().findFirst().orElse(null);
            if (ward != null) {
                Room room204 = saveRoom(ward, "204", RoomType.PATIENT_ROOM, "ROOM-204", AirflowType.STANDARD_LAMINAR, ReadinessStatus.READY_FOR_USE);
                saveBed(room204, "204", "BED-204", BedType.STANDARD_INPATIENT, OperationalStatus.VACANT_CLEAN);
                logger.info("Initialized sample Room ROOM-204 and Bed BED-204");
            }
        }
    }

    private Floor saveFloor(Building bld, int num, String code, String name) {
        Floor f = new Floor();
        f.setBuilding(bld);
        f.setFloorNumber(num);
        f.setFloorCode(code);
        f.setFloorName(name);
        f.setStatus("ACTIVE");
        return floorRepository.save(f);
    }

    private Ward saveWard(Floor floor, String code, String name, WardType type, String target, String current) {
        Ward w = new Ward();
        w.setFloor(floor);
        w.setWardCode(code);
        w.setName(name);
        w.setWardType(type);
        w.setHygieneTargetScore(new BigDecimal(target));
        w.setCurrentHygieneScore(new BigDecimal(current));
        w.setStatus("ACTIVE");
        return wardRepository.save(w);
    }

    private Room saveRoom(Ward ward, String num, RoomType type, String qr, AirflowType airflow, ReadinessStatus readiness) {
        Room r = new Room();
        r.setWard(ward);
        r.setRoomNumber(num);
        r.setRoomType(type);
        r.setQrCodeIdentifier(qr);
        r.setAirflowType(airflow);
        r.setReadinessStatus(readiness);
        r.setLastCleanedAt(LocalDateTime.now().minusHours(2));
        r.setLastDisinfectedAt(LocalDateTime.now().minusHours(2));
        return roomRepository.save(r);
    }

    private Bed saveBed(Room room, String num, String qr, BedType type, OperationalStatus status) {
        Bed b = new Bed();
        b.setRoom(room);
        b.setBedNumber(num);
        b.setQrCodeIdentifier(qr);
        b.setBedType(type);
        b.setOperationalStatus(status);
        b.setLastBedsheetChangeAt(LocalDateTime.now().minusHours(4));
        return bedRepository.save(b);
    }

    private void initializeLinenItems() {
        if (linenRepository.findByLinenCode("LINEN-1024").isEmpty()) {
            Linen promptLinen = new Linen();
            promptLinen.setLinenCode("LINEN-1024");
            promptLinen.setRfidTagOrBarcode("LINEN-1024");
            promptLinen.setLinenType(LinenType.BEDSHEET);
            promptLinen.setStatus(LinenStatus.CLEAN);
            promptLinen.setCurrentLocation("Central Linen Supply Bay 1");
            promptLinen.setWashCycleCount(7);
            promptLinen.setMaxWashCycles(60);
            promptLinen.setIssueDate(LocalDate.now().minusMonths(2));
            promptLinen.setLastWashedDate(LocalDate.now().minusDays(1));
            promptLinen.setDamageStatus(DamageStatus.NONE);
            linenRepository.save(promptLinen);
            logger.info("Initialized sample prompt Linen LINEN-1024");
        }

        if (linenRepository.count() <= 1) {
            Bed bed1 = bedRepository.findAll().stream().findFirst().orElse(null);

            Linen l1 = new Linen();
            l1.setLinenCode("LIN-BS-101");
            l1.setLinenType(LinenType.BEDSHEET);
            l1.setStatus(LinenStatus.CLEAN);
            l1.setCurrentLocation("Central Linen Storage Bay 1");
            l1.setWashCycleCount(4);
            l1.setMaxWashCycles(60);
            l1.setIssueDate(LocalDate.now().minusMonths(3));
            l1.setLastWashedDate(LocalDate.now().minusDays(1));
            l1.setDamageStatus(DamageStatus.NONE);
            linenRepository.save(l1);

            Linen l2 = new Linen();
            l2.setLinenCode("LIN-BS-102");
            l2.setLinenType(LinenType.BEDSHEET);
            l2.setStatus(LinenStatus.IN_USE);
            if (bed1 != null) {
                l2.setAssignedBed(bed1);
                if (bed1.getRoom() != null && bed1.getRoom().getWard() != null) {
                    l2.setAssignedWard(bed1.getRoom().getWard());
                    l2.setCurrentLocation("Ward: " + bed1.getRoom().getWard().getName() + " - Bed: " + bed1.getBedNumber());
                }
            } else {
                l2.setCurrentLocation("ICU Room 305 - Bed A");
            }
            l2.setWashCycleCount(11);
            l2.setMaxWashCycles(60);
            l2.setIssueDate(LocalDate.now().minusMonths(2));
            l2.setLastWashedDate(LocalDate.now().minusDays(2));
            l2.setDamageStatus(DamageStatus.NONE);
            linenRepository.save(l2);

            Linen l3 = new Linen();
            l3.setLinenCode("LIN-PC-201");
            l3.setLinenType(LinenType.PILLOW_COVER);
            l3.setStatus(LinenStatus.CLEAN);
            l3.setCurrentLocation("Central Linen Storage Bay 2");
            l3.setWashCycleCount(6);
            l3.setMaxWashCycles(50);
            l3.setIssueDate(LocalDate.now().minusMonths(3));
            l3.setLastWashedDate(LocalDate.now().minusDays(1));
            l3.setDamageStatus(DamageStatus.NONE);
            linenRepository.save(l3);

            Linen l4 = new Linen();
            l4.setLinenCode("LIN-PC-202");
            l4.setLinenType(LinenType.PILLOW_COVER);
            l4.setStatus(LinenStatus.DUE_FOR_CHANGE);
            l4.setCurrentLocation("ICU Room 305 - Bed A");
            if (bed1 != null) l4.setAssignedBed(bed1);
            l4.setWashCycleCount(18);
            l4.setMaxWashCycles(50);
            l4.setIssueDate(LocalDate.now().minusMonths(4));
            l4.setLastWashedDate(LocalDate.now().minusDays(5));
            l4.setDamageStatus(DamageStatus.NONE);
            linenRepository.save(l4);

            Linen l5 = new Linen();
            l5.setLinenCode("LIN-BL-301");
            l5.setLinenType(LinenType.BLANKET);
            l5.setStatus(LinenStatus.IN_LAUNDRY);
            l5.setCurrentLocation("Hospital Laundry Facility - Decontamination Washer #3");
            l5.setWashCycleCount(22);
            l5.setMaxWashCycles(60);
            l5.setIssueDate(LocalDate.now().minusMonths(5));
            l5.setLastWashedDate(LocalDate.now().minusDays(7));
            l5.setDamageStatus(DamageStatus.NONE);
            linenRepository.save(l5);

            Linen l6 = new Linen();
            l6.setLinenCode("LIN-PG-401");
            l6.setLinenType(LinenType.PATIENT_GOWN);
            l6.setStatus(LinenStatus.CLEAN);
            l6.setCurrentLocation("Sterile Gown Dispenser Station 3");
            l6.setWashCycleCount(8);
            l6.setMaxWashCycles(45);
            l6.setIssueDate(LocalDate.now().minusMonths(2));
            l6.setLastWashedDate(LocalDate.now().minusDays(1));
            l6.setDamageStatus(DamageStatus.NONE);
            linenRepository.save(l6);

            Linen l7 = new Linen();
            l7.setLinenCode("LIN-PG-402");
            l7.setLinenType(LinenType.PATIENT_GOWN);
            l7.setStatus(LinenStatus.DAMAGED);
            l7.setCurrentLocation("Linen Inspection & Repair Bay");
            l7.setWashCycleCount(32);
            l7.setMaxWashCycles(45);
            l7.setIssueDate(LocalDate.now().minusMonths(6));
            l7.setLastWashedDate(LocalDate.now().minusDays(10));
            l7.setDamageStatus(DamageStatus.TORN);
            l7.setDamageNotes("Torn seam along left sleeve from heavy autoclave cycle");
            linenRepository.save(l7);

            Linen l8 = new Linen();
            l8.setLinenCode("LIN-OT-501");
            l8.setLinenType(LinenType.OTHER);
            l8.setStatus(LinenStatus.RETIRED);
            l8.setCurrentLocation("Decommissioned Asset Depot");
            l8.setWashCycleCount(60);
            l8.setMaxWashCycles(60);
            l8.setIssueDate(LocalDate.now().minusYears(1));
            l8.setLastWashedDate(LocalDate.now().minusMonths(1));
            l8.setDamageStatus(DamageStatus.MINOR_WEAR);
            l8.setDamageNotes("End of lifecycle reached: 60 wash cycles completed");
            linenRepository.save(l8);

            logger.info("Initialized sample linen assets across all types and statuses");
        }
    }

    private void initializeEquipment() {
        if (equipmentRepository.count() > 0) {
            return;
        }
        Ward ward = wardRepository.findAll().stream().findFirst().orElse(null);
        Room room = roomRepository.findAll().stream().findFirst().orElse(null);

        // Create EQUIP-501 (AVAILABLE)
        Equipment eq1 = new Equipment();
        eq1.setName("Mobile Xenon UVC Decontamination Robot");
        eq1.setEquipmentCode("EQ-UVC-501");
        eq1.setSerialNumber("SN-UVC-8821");
        eq1.setCategory(EquipmentCategory.UVC_DISINFECTION_ROBOT);
        eq1.setQrCodeIdentifier("EQUIP-501");
        eq1.setStatus(EquipmentStatus.AVAILABLE);
        eq1.setCondition(EquipmentCondition.EXCELLENT);
        eq1.setLocationName("Operating Theatre Block A");
        eq1.setCurrentWard(ward);
        eq1.setCurrentRoom(room);
        eq1.setPurchaseDate(LocalDate.now().minusYears(1));
        eq1.setLastMaintenanceDate(LocalDate.now().minusDays(12));
        eq1.setNextMaintenanceDue(LocalDate.now().plusMonths(3));
        eq1.setModelNumber("XN-9000-TURBO");
        eq1.setManufacturer("Xenex Healthcare Diagnostics");
        eq1.setNotes("Pulsed high-energy xenon UV-C emitter for terminal surgical room decontamination.");
        eq1 = equipmentRepository.save(eq1);

        // EQUIP-502 (IN_USE)
        Equipment eq2 = new Equipment();
        eq2.setName("Intelligent ICU Mechanical Ventilator");
        eq2.setEquipmentCode("EQ-VENT-502");
        eq2.setSerialNumber("SN-VENT-9014");
        eq2.setCategory(EquipmentCategory.VENTILATOR);
        eq2.setQrCodeIdentifier("EQUIP-502");
        eq2.setStatus(EquipmentStatus.IN_USE);
        eq2.setCondition(EquipmentCondition.GOOD);
        eq2.setLocationName("ICU Critical Pod 2 - Room 204");
        eq2.setCurrentWard(ward);
        eq2.setCurrentRoom(room);
        eq2.setPurchaseDate(LocalDate.now().minusYears(2));
        eq2.setLastMaintenanceDate(LocalDate.now().minusDays(25));
        eq2.setNextMaintenanceDue(LocalDate.now().plusMonths(2));
        eq2.setModelNumber("HAM-C6-PRO");
        eq2.setManufacturer("Hamilton Medical Technologies");
        eq2.setNotes("High-tier closed-loop invasive and non-invasive ventilation station.");
        equipmentRepository.save(eq2);

        // EQUIP-503 (AVAILABLE)
        Equipment eq3 = new Equipment();
        eq3.setName("Multiparameter Patient Vital Signs Monitor");
        eq3.setEquipmentCode("EQ-MON-503");
        eq3.setSerialNumber("SN-MON-3312");
        eq3.setCategory(EquipmentCategory.PATIENT_MONITOR);
        eq3.setQrCodeIdentifier("EQUIP-503");
        eq3.setStatus(EquipmentStatus.AVAILABLE);
        eq3.setCondition(EquipmentCondition.GOOD);
        eq3.setLocationName("Emergency Trauma Bay 3");
        eq3.setCurrentWard(ward);
        eq3.setCurrentRoom(room);
        eq3.setPurchaseDate(LocalDate.now().minusMonths(8));
        eq3.setLastMaintenanceDate(LocalDate.now().minusDays(5));
        eq3.setNextMaintenanceDue(LocalDate.now().plusMonths(6));
        eq3.setModelNumber("MX-800-CARE");
        eq3.setManufacturer("Philips Healthcare");
        eq3.setNotes("Continuous 12-lead ECG, SpO2, EtCO2, and dual invasive BP monitoring.");
        equipmentRepository.save(eq3);

        // EQUIP-504 (MAINTENANCE)
        Equipment eq4 = new Equipment();
        eq4.setName("Automated Peritoneal Dialysis System");
        eq4.setEquipmentCode("EQ-DIA-504");
        eq4.setSerialNumber("SN-DIA-7120");
        eq4.setCategory(EquipmentCategory.DIALYSIS_MACHINE);
        eq4.setQrCodeIdentifier("EQUIP-504");
        eq4.setStatus(EquipmentStatus.MAINTENANCE);
        eq4.setCondition(EquipmentCondition.FAIR);
        eq4.setLocationName("Nephrology Biomedical Workshop");
        eq4.setPurchaseDate(LocalDate.now().minusYears(3));
        eq4.setLastMaintenanceDate(LocalDate.now().minusMonths(6));
        eq4.setNextMaintenanceDue(LocalDate.now().minusDays(10));
        eq4.setModelNumber("HOME-CHOICE-CLARIA");
        eq4.setManufacturer("Baxter Renal Care");
        eq4.setNotes("Currently scheduled for quarterly valve actuator replacement and flow calibration.");
        eq4 = equipmentRepository.save(eq4);

        // EQUIP-505 (DAMAGED)
        Equipment eq5 = new Equipment();
        eq5.setName("Precision Volumetric Infusion Pump");
        eq5.setEquipmentCode("EQ-INF-505");
        eq5.setSerialNumber("SN-INF-4488");
        eq5.setCategory(EquipmentCategory.INFUSION_PUMP);
        eq5.setQrCodeIdentifier("EQUIP-505");
        eq5.setStatus(EquipmentStatus.DAMAGED);
        eq5.setCondition(EquipmentCondition.POOR);
        eq5.setLocationName("Biomedical Quarantine Lab");
        eq5.setPurchaseDate(LocalDate.now().minusYears(2));
        eq5.setLastMaintenanceDate(LocalDate.now().minusMonths(4));
        eq5.setNextMaintenanceDue(LocalDate.now().minusDays(15));
        eq5.setModelNumber("INF-SPACE-PLUS");
        eq5.setManufacturer("B. Braun Medical");
        eq5.setNotes("Occlusion pressure optical sensor cracked following transport impact. Quarantine hold.");
        equipmentRepository.save(eq5);

        // EQUIP-506 (RETIRED)
        Equipment eq6 = new Equipment();
        eq6.setName("Biphasic Mobile Emergency Defibrillator");
        eq6.setEquipmentCode("EQ-DEF-506");
        eq6.setSerialNumber("SN-DEF-1102");
        eq6.setCategory(EquipmentCategory.DEFIBRILLATOR);
        eq6.setQrCodeIdentifier("EQUIP-506");
        eq6.setStatus(EquipmentStatus.RETIRED);
        eq6.setCondition(EquipmentCondition.CRITICAL);
        eq6.setLocationName("Central Decommissioning Depot");
        eq6.setPurchaseDate(LocalDate.now().minusYears(10));
        eq6.setLastMaintenanceDate(LocalDate.now().minusYears(1));
        eq6.setNextMaintenanceDue(LocalDate.now().minusMonths(6));
        eq6.setModelNumber("LP-12-LEGACY");
        eq6.setManufacturer("Physio-Control Medtronic");
        eq6.setNotes("Decommissioned after 10-year end-of-life cycle. Battery pack and capacitor obsolete.");
        equipmentRepository.save(eq6);

        // EQUIP-507 (AVAILABLE, but overdue for maintenance! Tests auto-detection!)
        Equipment eq7 = new Equipment();
        eq7.setName("High-Frequency Mobile Digital C-Arm X-Ray");
        eq7.setEquipmentCode("EQ-XRAY-507");
        eq7.setSerialNumber("SN-XRAY-6502");
        eq7.setCategory(EquipmentCategory.PORTABLE_XRAY);
        eq7.setQrCodeIdentifier("EQUIP-507");
        eq7.setStatus(EquipmentStatus.AVAILABLE);
        eq7.setCondition(EquipmentCondition.GOOD);
        eq7.setLocationName("Surgical Imaging Suite 2");
        eq7.setPurchaseDate(LocalDate.now().minusYears(1));
        eq7.setLastMaintenanceDate(LocalDate.now().minusMonths(6));
        eq7.setNextMaintenanceDue(LocalDate.now().minusDays(2)); // OVERDUE!
        eq7.setModelNumber("CIOS-SELECT-FD");
        eq7.setManufacturer("Siemens Healthineers");
        eq7.setNotes("Annual radiation safety dosimetry and collimator verification scheduled.");
        equipmentRepository.save(eq7);

        // Seed Maintenance Logs if empty
        if (maintenanceLogRepository.count() == 0) {
            MaintenanceLog m1 = new MaintenanceLog();
            m1.setEquipment(eq1);
            m1.setMaintenanceType(MaintenanceType.PREVENTIVE_PLANNED);
            m1.setPartsReplaced("UV-C high-output xenon flash lamps (x2), optical sensor quartz window");
            m1.setCost(new BigDecimal("450.00"));
            m1.setStatus("SUCCESSFUL_PASSED");
            m1.setNextScheduledDate(LocalDate.now().plusMonths(3));
            m1.setRemarks("Routine 200-hour flashlamp bulb replacement. Output irradiance calibrated to 254nm standard.");
            m1.setPerformedByStaffName("Dr. Marcus Vance (Chief Biomedical Engineer)");
            m1.setPerformedAt(LocalDateTime.now().minusDays(12));
            maintenanceLogRepository.save(m1);

            MaintenanceLog m2 = new MaintenanceLog();
            m2.setEquipment(eq4);
            m2.setMaintenanceType(MaintenanceType.CORRECTIVE_BREAKDOWN);
            m2.setPartsReplaced("Peristaltic pump tubing cartridge, pressure transducer diaphragm");
            m2.setCost(new BigDecimal("820.00"));
            m2.setStatus("UNDER_OBSERVATION");
            m2.setNextScheduledDate(LocalDate.now().minusDays(10));
            m2.setRemarks("Fluid pathway pressure sensor drift corrected. Awaiting final sterility flush verification.");
            m2.setPerformedByStaffName("Elena Rostova (Senior Bio-Technician)");
            m2.setPerformedAt(LocalDateTime.now().minusMonths(6));
            maintenanceLogRepository.save(m2);
        }

        // Seed Equipment History if empty
        if (equipmentHistoryRepository.count() == 0) {
            EquipmentHistory h1 = new EquipmentHistory(
                    eq1,
                    "MAINTENANCE_PERFORMED",
                    EquipmentStatus.MAINTENANCE,
                    EquipmentStatus.AVAILABLE,
                    eq1.getLocationName(),
                    eq1.getLocationName(),
                    EquipmentCondition.GOOD,
                    EquipmentCondition.EXCELLENT,
                    "Dr. Marcus Vance (Chief Biomedical Engineer)",
                    "Preventive maintenance completed: Xenon flashlamps replaced and calibrated."
            );
            equipmentHistoryRepository.save(h1);

            EquipmentHistory h2 = new EquipmentHistory(
                    eq4,
                    "STATUS_UPDATE",
                    EquipmentStatus.AVAILABLE,
                    EquipmentStatus.MAINTENANCE,
                    "Ward Nephrology Room 102",
                    "Nephrology Biomedical Workshop",
                    EquipmentCondition.GOOD,
                    EquipmentCondition.FAIR,
                    "Elena Rostova (Senior Bio-Technician)",
                    "Transferred to workshop due to flow rate anomaly warning."
            );
            equipmentHistoryRepository.save(h2);
        }

        logger.info("Initialized comprehensive hospital equipment inventory, maintenance records, and audit history");
    }

    private void initializeCleaningTasks() {
        if (taskRepository.count() == 0) {
            User admin = userRepository.findByEmail("admin@hospital.com").orElse(null);
            Room room204 = roomRepository.findByQrCodeIdentifier("ROOM-204").orElse(null);
            Bed bed204 = bedRepository.findByQrCodeIdentifier("BED-204").orElse(null);

            // 1. ROOM Cleaning Task (COMPLETED)
            Task taskRoom = new Task();
            taskRoom.setTaskCode("TASK-CLN-101");
            taskRoom.setLocationName("Inpatient Room 204 (West Wing)");
            taskRoom.setLocationType(CleaningLocationType.ROOM);
            taskRoom.setTargetQrCode("ROOM-204");
            taskRoom.setTargetRoom(room204);
            taskRoom.setTaskType(TaskType.TERMINAL_ROOM_CLEAN);
            taskRoom.setPriority(TaskPriority.URGENT);
            taskRoom.setStatus(TaskStatus.COMPLETED);
            taskRoom.setAssignedStaffName("Nurse Sarah Jenkins (Sanitation Lead)");
            taskRoom.setCompletedByStaffName("Nurse Sarah Jenkins (Sanitation Lead)");
            taskRoom.setScheduledStartTime(LocalDateTime.now().minusHours(2));
            taskRoom.setActualStartTime(LocalDateTime.now().minusMinutes(110));
            taskRoom.setActualEndTime(LocalDateTime.now().minusMinutes(70));
            taskRoom.setSpecialInstructions("Perform full biohazard terminal clean post-patient discharge.");
            taskRoom.setNotes("Terminal clean completed with hospital-grade quaternary spray. All touch surfaces disinfected.");
            taskRoom.setAssignedBy(admin);
            taskRepository.save(taskRoom);

            CleaningLog log1 = new CleaningLog();
            log1.setTask(taskRoom);
            log1.setRoom(room204);
            log1.setLocationName(taskRoom.getLocationName());
            log1.setLocationType(CleaningLocationType.ROOM);
            log1.setPerformedBy(admin);
            log1.setPerformedByStaffName("Nurse Sarah Jenkins (Sanitation Lead)");
            log1.setCleaningMethod(CleaningMethod.SURFACE_CHEMICAL_WIPE);
            log1.setDisinfectantUsed("Hospital-Grade Quaternary Disinfectant (Virex II 256)");
            log1.setQrScannedToken("ROOM-204");
            log1.setHygieneScorePostClean(new BigDecimal("99.20"));
            log1.setStatus("COMPLETED");
            log1.setNotes("Room sanitized to surgical turnover grade. Ready for patient admission.");
            log1.setStartedAt(taskRoom.getActualStartTime());
            log1.setCompletedAt(taskRoom.getActualEndTime());
            cleaningLogRepository.save(log1);

            // 2. BED Cleaning Task (IN_PROGRESS)
            Task taskBed = new Task();
            taskBed.setTaskCode("TASK-CLN-102");
            taskBed.setLocationName("Bed B-204-A (Room 204)");
            taskBed.setLocationType(CleaningLocationType.BED);
            taskBed.setTargetQrCode("BED-204");
            taskBed.setTargetBed(bed204);
            taskBed.setTaskType(TaskType.BED_DISINFECTION);
            taskBed.setPriority(TaskPriority.URGENT);
            taskBed.setStatus(TaskStatus.IN_PROGRESS);
            taskBed.setAssignedStaffName("Robert Chang (Sterile Services)");
            taskBed.setScheduledStartTime(LocalDateTime.now().minusMinutes(45));
            taskBed.setActualStartTime(LocalDateTime.now().minusMinutes(30));
            taskBed.setSpecialInstructions("Strip soiled linen, apply antimicrobial mattress wrap, and disinfect side-rails.");
            taskBed.setNotes("Linen stripped. Currently applying bleach-free antimicrobial disinfectant to mattress envelope.");
            taskBed.setAssignedBy(admin);
            taskRepository.save(taskBed);

            // 3. TOILET Cleaning Task (OVERDUE)
            Task taskToilet = new Task();
            taskToilet.setTaskCode("TASK-CLN-103");
            taskToilet.setLocationName("Public Restroom Complex - Ward 2");
            taskToilet.setLocationType(CleaningLocationType.TOILET);
            taskToilet.setTargetQrCode("TOILET-W2-01");
            taskToilet.setTaskType(TaskType.TOILET_DEEP_CLEAN);
            taskToilet.setPriority(TaskPriority.STAT_EMERGENCY);
            taskToilet.setStatus(TaskStatus.OVERDUE);
            taskToilet.setAssignedStaffName("Maria Gonzalez (Hygiene Tech)");
            taskToilet.setScheduledStartTime(LocalDateTime.now().minusHours(3));
            taskToilet.setSpecialInstructions("Deep steam sterilization of ceramic fixtures and replenish antimicrobial soap.");
            taskToilet.setNotes("Scheduled hourly inspection missed. Needs urgent sanitation response.");
            taskToilet.setAssignedBy(admin);
            taskRepository.save(taskToilet);

            // 4. CORRIDOR Cleaning Task (COMPLETED)
            Task taskCorr = new Task();
            taskCorr.setTaskCode("TASK-CLN-104");
            taskCorr.setLocationName("Level 3 North Hallway Corridor");
            taskCorr.setLocationType(CleaningLocationType.CORRIDOR);
            taskCorr.setTargetQrCode("CORR-L3-N");
            taskCorr.setTaskType(TaskType.CORRIDOR_SANITY_MOP);
            taskCorr.setPriority(TaskPriority.ROUTINE);
            taskCorr.setStatus(TaskStatus.COMPLETED);
            taskCorr.setAssignedStaffName("David Miller (Environmental Operations)");
            taskCorr.setCompletedByStaffName("David Miller (Environmental Operations)");
            taskCorr.setScheduledStartTime(LocalDateTime.now().minusHours(4));
            taskCorr.setActualStartTime(LocalDateTime.now().minusHours(4));
            taskCorr.setActualEndTime(LocalDateTime.now().minusHours(3));
            taskCorr.setSpecialInstructions("Machine scrubbing and high-traction sanitizing wet mop.");
            taskCorr.setNotes("Passed high-efficiency floor scrubber with neutralized bio-disinfectant.");
            taskCorr.setAssignedBy(admin);
            taskRepository.save(taskCorr);

            CleaningLog log2 = new CleaningLog();
            log2.setTask(taskCorr);
            log2.setLocationName(taskCorr.getLocationName());
            log2.setLocationType(CleaningLocationType.CORRIDOR);
            log2.setPerformedBy(admin);
            log2.setPerformedByStaffName("David Miller (Environmental Operations)");
            log2.setCleaningMethod(CleaningMethod.STEAM_STERILIZATION);
            log2.setDisinfectantUsed("Peracetic Acid Solution (0.2%)");
            log2.setQrScannedToken("CORR-L3-N");
            log2.setHygieneScorePostClean(new BigDecimal("96.80"));
            log2.setStatus("COMPLETED");
            log2.setNotes("Corridor floor polished and sterilized. Floor friction coefficient compliant.");
            log2.setStartedAt(taskCorr.getActualStartTime());
            log2.setCompletedAt(taskCorr.getActualEndTime());
            cleaningLogRepository.save(log2);

            // 5. WAITING AREA Cleaning Task (VERIFIED)
            Task taskWait = new Task();
            taskWait.setTaskCode("TASK-CLN-105");
            taskWait.setLocationName("Emergency Reception Waiting Lounge");
            taskWait.setLocationType(CleaningLocationType.WAITING_AREA);
            taskWait.setTargetQrCode("WAIT-ER-01");
            taskWait.setTaskType(TaskType.WAITING_AREA_SANITATION);
            taskWait.setPriority(TaskPriority.URGENT);
            taskWait.setStatus(TaskStatus.VERIFIED);
            taskWait.setAssignedStaffName("Elena Rostova (Sanitation)");
            taskWait.setCompletedByStaffName("Elena Rostova (Sanitation)");
            taskWait.setVerifiedByStaffName("Dr. Vance (Chief Hygiene Officer)");
            taskWait.setScheduledStartTime(LocalDateTime.now().minusHours(5));
            taskWait.setActualStartTime(LocalDateTime.now().minusHours(5));
            taskWait.setActualEndTime(LocalDateTime.now().minusHours(4));
            taskWait.setSpecialInstructions("High-frequency touchpoint wipe-down and aerosol mist disinfection.");
            taskWait.setNotes("Misting and electrostatic spray complete. Verified compliant with hospital infection control standard.");
            taskWait.setAssignedBy(admin);
            taskRepository.save(taskWait);

            CleaningLog log3 = new CleaningLog();
            log3.setTask(taskWait);
            log3.setLocationName(taskWait.getLocationName());
            log3.setLocationType(CleaningLocationType.WAITING_AREA);
            log3.setPerformedBy(admin);
            log3.setPerformedByStaffName("Elena Rostova (Sanitation)");
            log3.setVerifiedByStaffName("Dr. Vance (Chief Hygiene Officer)");
            log3.setCleaningMethod(CleaningMethod.UVC_IRRADIATION);
            log3.setDisinfectantUsed("Hydrogen Peroxide Dry Fog Vapor + UV-C Mobile Lamp");
            log3.setQrScannedToken("WAIT-ER-01");
            log3.setHygieneScorePostClean(new BigDecimal("99.50"));
            log3.setStatus("COMPLETED");
            log3.setNotes("Complete airborne and surface microbial eradication certified.");
            log3.setStartedAt(taskWait.getActualStartTime());
            log3.setCompletedAt(taskWait.getActualEndTime());
            cleaningLogRepository.save(log3);

            // 6. HANDWASH STATION Cleaning Task (PENDING)
            Task taskHwash = new Task();
            taskHwash.setTaskCode("TASK-CLN-106");
            taskHwash.setLocationName("ICU Central Handwash Station #1");
            taskHwash.setLocationType(CleaningLocationType.HANDWASH_STATION);
            taskHwash.setTargetQrCode("HWASH-ICU-01");
            taskHwash.setTaskType(TaskType.HANDWASH_STATION_SERVICE);
            taskHwash.setPriority(TaskPriority.URGENT);
            taskHwash.setStatus(TaskStatus.PENDING);
            taskHwash.setAssignedStaffName("James Wilson (Sterile Tech)");
            taskHwash.setScheduledStartTime(LocalDateTime.now().plusHours(2));
            taskHwash.setSpecialInstructions("Inspect chlorhexidine refill cartridge, wipe faucet sensor, flush drains.");
            taskHwash.setNotes("Routine pre-shift hygiene check and refill scheduled.");
            taskHwash.setAssignedBy(admin);
            taskRepository.save(taskHwash);

            logger.info("Initialized sample cleaning tasks and audit logs across all 6 locations (Rooms, Beds, Toilets, Corridors, Waiting Areas, Handwash Stations)");
        }
    }
}
