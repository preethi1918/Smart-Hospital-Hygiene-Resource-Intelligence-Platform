package com.smarthospital.controller;

import com.smarthospital.dto.ApiResponse;
import com.smarthospital.dto.InventoryDtos;
import com.smarthospital.model.enums.InventoryCategory;
import com.smarthospital.model.enums.InventoryStatus;
import com.smarthospital.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'STORE_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR', 'CLEANING_STAFF')")
    public ResponseEntity<ApiResponse<List<InventoryDtos.ItemResponse>>> listItems(
            @RequestParam(required = false) InventoryCategory category,
            @RequestParam(required = false) InventoryStatus status,
            @RequestParam(required = false) Integer wardId) {
        return ResponseEntity.ok(ApiResponse.success("Inventory items fetched",
                inventoryService.listItems(category, status, wardId)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'STORE_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<InventoryDtos.ItemResponse>> getItem(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Inventory item fetched", inventoryService.getItem(id)));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'STORE_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getStats() {
        return ResponseEntity.ok(ApiResponse.success("Inventory metrics fetched", inventoryService.getInventoryStats()));
    }

    @GetMapping("/alerts/low-stock")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'STORE_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<InventoryDtos.ItemResponse>>> getLowStockAlerts() {
        return ResponseEntity.ok(ApiResponse.success("Low-stock items fetched", inventoryService.getLowStockAlerts()));
    }

    @GetMapping("/alerts/expiring")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'STORE_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<InventoryDtos.ItemResponse>>> getExpiringItems(
            @RequestParam(defaultValue = "30") int days) {
        return ResponseEntity.ok(ApiResponse.success("Expiring inventory items fetched",
                inventoryService.getExpiringItems(days)));
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasAnyRole('ADMIN', 'HOSPITAL_MANAGER', 'STORE_MANAGER', 'HYGIENE_SUPERVISOR', 'AUDITOR')")
    public ResponseEntity<ApiResponse<List<InventoryDtos.TransactionResponse>>> listTransactions(
            @RequestParam(required = false) Long itemId) {
        return ResponseEntity.ok(ApiResponse.success("Inventory transaction history fetched",
                inventoryService.listTransactions(itemId)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STORE_MANAGER')")
    public ResponseEntity<ApiResponse<InventoryDtos.ItemResponse>> createItem(
            @Valid @RequestBody InventoryDtos.ItemRequest request) {
        return new ResponseEntity<>(ApiResponse.created("Inventory SKU registered",
                inventoryService.createItem(request)), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STORE_MANAGER')")
    public ResponseEntity<ApiResponse<InventoryDtos.ItemResponse>> updateItem(
            @PathVariable Long id,
            @Valid @RequestBody InventoryDtos.ItemRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Inventory SKU updated", inventoryService.updateItem(id, request)));
    }

    @PostMapping("/{id}/stock-in")
    @PreAuthorize("hasAnyRole('ADMIN', 'STORE_MANAGER', 'HOSPITAL_MANAGER')")
    public ResponseEntity<ApiResponse<InventoryDtos.ItemResponse>> stockIn(
            @PathVariable Long id,
            @Valid @RequestBody InventoryDtos.StockMovementRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Stock-in recorded", inventoryService.stockIn(id, request)));
    }

    @PostMapping("/{id}/stock-out")
    @PreAuthorize("hasAnyRole('ADMIN', 'STORE_MANAGER', 'HOSPITAL_MANAGER', 'CLEANING_STAFF', 'HYGIENE_SUPERVISOR')")
    public ResponseEntity<ApiResponse<InventoryDtos.ItemResponse>> stockOut(
            @PathVariable Long id,
            @Valid @RequestBody InventoryDtos.StockMovementRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Stock-out issued", inventoryService.stockOut(id, request)));
    }

    @PatchMapping("/{id}/reorder")
    @PreAuthorize("hasAnyRole('ADMIN', 'STORE_MANAGER', 'HOSPITAL_MANAGER')")
    public ResponseEntity<ApiResponse<InventoryDtos.ItemResponse>> markReorder(
            @PathVariable Long id,
            @RequestParam(required = false) String referenceCode) {
        return ResponseEntity.ok(ApiResponse.success("Reorder status updated",
                inventoryService.markReorderPlaced(id, referenceCode)));
    }
}
