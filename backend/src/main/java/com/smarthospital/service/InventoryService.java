package com.smarthospital.service;

import com.smarthospital.dto.InventoryDtos;
import com.smarthospital.exception.BadRequestException;
import com.smarthospital.exception.DuplicateResourceException;
import com.smarthospital.exception.ResourceNotFoundException;
import com.smarthospital.model.Inventory;
import com.smarthospital.model.InventoryTransaction;
import com.smarthospital.model.User;
import com.smarthospital.model.Ward;
import com.smarthospital.model.enums.InventoryCategory;
import com.smarthospital.model.enums.InventoryStatus;
import com.smarthospital.model.enums.InventoryTransactionType;
import com.smarthospital.repository.InventoryRepository;
import com.smarthospital.repository.InventoryTransactionRepository;
import com.smarthospital.repository.UserRepository;
import com.smarthospital.repository.WardRepository;
import com.smarthospital.security.UserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final WardRepository wardRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public InventoryService(InventoryRepository inventoryRepository,
                            InventoryTransactionRepository transactionRepository,
                            WardRepository wardRepository,
                            UserRepository userRepository,
                            AuditService auditService) {
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.wardRepository = wardRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<InventoryDtos.ItemResponse> listItems(InventoryCategory category, InventoryStatus status, Integer wardId) {
        return inventoryRepository.findAllByOrderByItemNameAsc().stream()
                .filter(i -> category == null || i.getCategory() == category)
                .filter(i -> status == null || i.getStatus() == status)
                .filter(i -> wardId == null || (i.getWard() != null && i.getWard().getWardId().equals(wardId)))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public InventoryDtos.ItemResponse getItem(Long id) {
        return toResponse(inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory item not found: " + id)));
    }

    @Transactional
    public InventoryDtos.ItemResponse createItem(InventoryDtos.ItemRequest req) {
        if (inventoryRepository.findByItemCode(req.getItemCode().trim()).isPresent()) {
            throw new DuplicateResourceException("Item code already exists: " + req.getItemCode());
        }
        Inventory item = new Inventory();
        applyFields(item, req);
        item.setStatus(computeStatus(item.getCurrentStock(), item.getMinimumThreshold(), null));
        if (item.getCurrentStock() > 0) {
            item.setLastRestockedAt(LocalDateTime.now());
        }

        Inventory saved = inventoryRepository.save(item);
        if (saved.getCurrentStock() > 0) {
            recordTransaction(saved, InventoryTransactionType.STOCK_IN, saved.getCurrentStock(),
                    0, saved.getCurrentStock(), saved.getWard(), "INIT-" + saved.getItemCode(), "Initial stock registration");
        }
        auditService.logStateChange("INVENTORY_CREATED", "INVENTORY", saved.getItemCode(), null,
                Map.of("stock", saved.getCurrentStock(), "status", saved.getStatus().name()),
                "Registered inventory SKU " + saved.getItemCode() + " (" + saved.getItemName() + ")");
        return toResponse(saved);
    }

    @Transactional
    public InventoryDtos.ItemResponse updateItem(Long id, InventoryDtos.ItemRequest req) {
        Inventory item = inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory item not found: " + id));
        String prevStatus = item.getStatus().name();
        int prevStock = item.getCurrentStock();
        applyFields(item, req);
        item.setStatus(computeStatus(item.getCurrentStock(), item.getMinimumThreshold(), item.getStatus()));
        Inventory saved = inventoryRepository.save(item);
        if (saved.getCurrentStock() != prevStock) {
            recordTransaction(saved, InventoryTransactionType.ADJUSTMENT, saved.getCurrentStock() - prevStock,
                    prevStock, saved.getCurrentStock(), saved.getWard(), "ADJ-" + saved.getItemCode(), "Manual inventory adjustment");
        }
        auditService.logStateChange("INVENTORY_UPDATED", "INVENTORY", saved.getItemCode(),
                Map.of("stock", prevStock, "status", prevStatus),
                Map.of("stock", saved.getCurrentStock(), "status", saved.getStatus().name()),
                "Updated inventory item " + saved.getItemCode());
        return toResponse(saved);
    }

    @Transactional
    public InventoryDtos.ItemResponse stockIn(Long id, InventoryDtos.StockMovementRequest req) {
        Inventory item = inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory item not found: " + id));
        int before = item.getCurrentStock();
        int after = before + req.getQuantity();
        item.setCurrentStock(after);
        item.setLastRestockedAt(LocalDateTime.now());
        if (req.getBatchNumber() != null && !req.getBatchNumber().isBlank()) {
            item.setBatchNumber(req.getBatchNumber().trim());
        }
        if (req.getExpiryDate() != null) {
            item.setExpiryDate(req.getExpiryDate());
        }
        item.setStatus(computeStatus(after, item.getMinimumThreshold(), null));
        Inventory saved = inventoryRepository.save(item);

        Ward ward = req.getWardId() != null ? wardRepository.findById(req.getWardId()).orElse(saved.getWard()) : saved.getWard();
        recordTransaction(saved, InventoryTransactionType.STOCK_IN, req.getQuantity(), before, after, ward,
                req.getReferenceCode() != null ? req.getReferenceCode() : "PO-" + System.currentTimeMillis() % 100000,
                req.getNotes() != null ? req.getNotes() : "Stock-in replenishment");

        auditService.logStateChange("INVENTORY_STOCK_IN", "INVENTORY", saved.getItemCode(),
                Map.of("stock", before), Map.of("stock", after, "added", req.getQuantity()),
                "Stock-in +" + req.getQuantity() + " " + saved.getUnitOfMeasure() + " for " + saved.getItemCode());
        return toResponse(saved);
    }

    @Transactional
    public InventoryDtos.ItemResponse stockOut(Long id, InventoryDtos.StockMovementRequest req) {
        Inventory item = inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory item not found: " + id));
        int before = item.getCurrentStock();
        if (req.getQuantity() > before) {
            throw new BadRequestException("Insufficient stock for " + item.getItemCode()
                    + ": available " + before + ", requested " + req.getQuantity());
        }
        int after = before - req.getQuantity();
        item.setCurrentStock(after);
        item.setStatus(computeStatus(after, item.getMinimumThreshold(), item.getStatus()));
        Inventory saved = inventoryRepository.save(item);

        Ward ward = req.getWardId() != null ? wardRepository.findById(req.getWardId()).orElse(saved.getWard()) : saved.getWard();
        recordTransaction(saved, InventoryTransactionType.STOCK_OUT, -req.getQuantity(), before, after, ward,
                req.getReferenceCode() != null ? req.getReferenceCode() : "ISS-" + System.currentTimeMillis() % 100000,
                req.getNotes() != null ? req.getNotes() : "Ward consumption / stock issue");

        auditService.logStateChange("INVENTORY_STOCK_OUT", "INVENTORY", saved.getItemCode(),
                Map.of("stock", before), Map.of("stock", after, "issued", req.getQuantity()),
                "Stock-out -" + req.getQuantity() + " " + saved.getUnitOfMeasure() + " from " + saved.getItemCode());
        return toResponse(saved);
    }

    @Transactional
    public InventoryDtos.ItemResponse markReorderPlaced(Long id, String referenceCode) {
        Inventory item = inventoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory item not found: " + id));
        item.setStatus(InventoryStatus.REORDER_PLACED);
        Inventory saved = inventoryRepository.save(item);
        auditService.logAction("INVENTORY_REORDER_PLACED", "INVENTORY", saved.getItemCode(),
                "Purchase reorder placed for " + saved.getItemCode() + (referenceCode != null ? " Ref: " + referenceCode : ""));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<InventoryDtos.ItemResponse> getLowStockAlerts() {
        return inventoryRepository.findAllByOrderByItemNameAsc().stream()
                .filter(i -> i.getCurrentStock() <= i.getMinimumThreshold()
                        || i.getStatus() == InventoryStatus.LOW_STOCK
                        || i.getStatus() == InventoryStatus.CRITICAL_DEPLETED)
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<InventoryDtos.ItemResponse> getExpiringItems(int days) {
        LocalDate cutoff = LocalDate.now().plusDays(Math.max(1, days));
        return inventoryRepository.findByExpiryDateIsNotNullAndExpiryDateBefore(cutoff).stream()
                .sorted(Comparator.comparing(Inventory::getExpiryDate))
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<InventoryDtos.TransactionResponse> listTransactions(Long itemId) {
        List<InventoryTransaction> list = itemId != null
                ? transactionRepository.findByInventory_ItemIdOrderByTransactionAtDesc(itemId)
                : transactionRepository.findAllByOrderByTransactionAtDesc();
        return list.stream().map(this::toTxResponse).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getInventoryStats() {
        List<Inventory> items = inventoryRepository.findAll();
        long lowStock = items.stream().filter(i -> i.getCurrentStock() > 0 && i.getCurrentStock() <= i.getMinimumThreshold()).count();
        long critical = items.stream().filter(i -> i.getCurrentStock() <= 0 || i.getStatus() == InventoryStatus.CRITICAL_DEPLETED).count();
        LocalDate cutoff = LocalDate.now().plusDays(30);
        long expiringSoon = items.stream().filter(i -> i.getExpiryDate() != null && !i.getExpiryDate().isAfter(cutoff)).count();
        int totalUnits = items.stream().mapToInt(i -> i.getCurrentStock() != null ? i.getCurrentStock() : 0).sum();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalSkus", items.size());
        stats.put("totalUnitsInStock", totalUnits);
        stats.put("adequateCount", items.stream().filter(i -> i.getStatus() == InventoryStatus.ADEQUATE).count());
        stats.put("lowStockCount", lowStock);
        stats.put("criticalDepletedCount", critical);
        stats.put("expiringWithin30Days", expiringSoon);
        stats.put("totalTransactions", transactionRepository.count());
        return stats;
    }

    private void applyFields(Inventory item, InventoryDtos.ItemRequest req) {
        item.setItemCode(req.getItemCode().trim());
        item.setItemName(req.getItemName().trim());
        item.setCategory(req.getCategory());
        item.setCurrentStock(req.getCurrentStock() != null ? req.getCurrentStock() : 0);
        item.setUnitOfMeasure(req.getUnitOfMeasure().trim());
        item.setMinimumThreshold(req.getMinimumThreshold() != null ? req.getMinimumThreshold() : 10);
        item.setReorderQuantity(req.getReorderQuantity() != null ? req.getReorderQuantity() : 50);
        item.setExpiryDate(req.getExpiryDate());
        item.setSupplierName(req.getSupplierName());
        item.setSupplierContact(req.getSupplierContact());
        item.setBatchNumber(req.getBatchNumber());
        item.setLocationName(req.getLocationName() != null ? req.getLocationName() : "Central Hospital Depot");
        item.setNotes(req.getNotes());
        if (req.getWardId() != null) {
            Ward w = wardRepository.findById(req.getWardId())
                    .orElseThrow(() -> new ResourceNotFoundException("Ward not found: " + req.getWardId()));
            item.setWard(w);
        } else {
            item.setWard(null);
        }
    }

    private InventoryStatus computeStatus(int stock, int minThreshold, InventoryStatus existingStatus) {
        if (stock <= 0) return InventoryStatus.CRITICAL_DEPLETED;
        if (stock <= minThreshold) {
            return existingStatus == InventoryStatus.REORDER_PLACED ? InventoryStatus.REORDER_PLACED : InventoryStatus.LOW_STOCK;
        }
        return InventoryStatus.ADEQUATE;
    }

    private void recordTransaction(Inventory item, InventoryTransactionType type, int change,
                                   int before, int after, Ward ward, String ref, String notes) {
        InventoryTransaction tx = new InventoryTransaction();
        tx.setInventory(item);
        tx.setTransactionType(type);
        tx.setQuantityChange(change);
        tx.setStockBefore(before);
        tx.setStockAfter(after);
        tx.setWard(ward);
        tx.setReferenceCode(ref);
        User user = resolveCurrentUser();
        tx.setPerformedBy(user);
        tx.setPerformedByName(user != null ? user.getFullName() : "Store Operations");
        tx.setNotes(notes);
        tx.setTransactionAt(LocalDateTime.now());
        transactionRepository.save(tx);
    }

    private InventoryDtos.ItemResponse toResponse(Inventory i) {
        InventoryDtos.ItemResponse dto = new InventoryDtos.ItemResponse();
        dto.setItemId(i.getItemId());
        dto.setItemCode(i.getItemCode());
        dto.setItemName(i.getItemName());
        dto.setCategory(i.getCategory());
        if (i.getWard() != null) {
            dto.setWardId(i.getWard().getWardId());
            dto.setWardName(i.getWard().getName());
        }
        dto.setCurrentStock(i.getCurrentStock());
        dto.setUnitOfMeasure(i.getUnitOfMeasure());
        dto.setMinimumThreshold(i.getMinimumThreshold());
        dto.setReorderQuantity(i.getReorderQuantity());
        dto.setStatus(i.getStatus());
        dto.setLastRestockedAt(i.getLastRestockedAt());
        dto.setExpiryDate(i.getExpiryDate());
        LocalDate now = LocalDate.now();
        dto.setExpired(i.getExpiryDate() != null && i.getExpiryDate().isBefore(now));
        dto.setExpiringSoon(i.getExpiryDate() != null && !i.getExpiryDate().isAfter(now.plusDays(30)));
        dto.setSupplierName(i.getSupplierName());
        dto.setSupplierContact(i.getSupplierContact());
        dto.setBatchNumber(i.getBatchNumber());
        dto.setLocationName(i.getLocationName());
        dto.setNotes(i.getNotes());
        dto.setUpdatedAt(i.getUpdatedAt());
        return dto;
    }

    private InventoryDtos.TransactionResponse toTxResponse(InventoryTransaction tx) {
        InventoryDtos.TransactionResponse dto = new InventoryDtos.TransactionResponse();
        dto.setTransactionId(tx.getTransactionId());
        dto.setItemId(tx.getInventory().getItemId());
        dto.setItemCode(tx.getInventory().getItemCode());
        dto.setItemName(tx.getInventory().getItemName());
        dto.setTransactionType(tx.getTransactionType().name());
        dto.setQuantityChange(tx.getQuantityChange());
        dto.setStockBefore(tx.getStockBefore());
        dto.setStockAfter(tx.getStockAfter());
        dto.setWardName(tx.getWard() != null ? tx.getWard().getName() : "Central Hospital Depot");
        dto.setReferenceCode(tx.getReferenceCode());
        dto.setPerformedByName(tx.getPerformedByName());
        dto.setNotes(tx.getNotes());
        dto.setTransactionAt(tx.getTransactionAt());
        return dto;
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal up && up.getUserId() != null) {
            return userRepository.findById(up.getUserId()).orElse(null);
        }
        return null;
    }
}
