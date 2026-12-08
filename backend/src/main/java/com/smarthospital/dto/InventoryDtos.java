package com.smarthospital.dto;

import com.smarthospital.model.enums.InventoryCategory;
import com.smarthospital.model.enums.InventoryStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class InventoryDtos {

    public static class ItemRequest {
        @NotBlank(message = "Item code is required")
        private String itemCode;
        @NotBlank(message = "Item name is required")
        private String itemName;
        @NotNull(message = "Category is required")
        private InventoryCategory category;
        private Integer wardId;
        @Min(value = 0, message = "Current stock cannot be negative")
        private Integer currentStock = 0;
        @NotBlank(message = "Unit of measure is required")
        private String unitOfMeasure;
        @Min(value = 0)
        private Integer minimumThreshold = 10;
        @Min(value = 1)
        private Integer reorderQuantity = 50;
        private LocalDate expiryDate;
        private String supplierName;
        private String supplierContact;
        private String batchNumber;
        private String locationName = "Central Hospital Depot";
        private String notes;

        public String getItemCode() { return itemCode; }
        public void setItemCode(String itemCode) { this.itemCode = itemCode; }
        public String getItemName() { return itemName; }
        public void setItemName(String itemName) { this.itemName = itemName; }
        public InventoryCategory getCategory() { return category; }
        public void setCategory(InventoryCategory category) { this.category = category; }
        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public Integer getCurrentStock() { return currentStock; }
        public void setCurrentStock(Integer currentStock) { this.currentStock = currentStock; }
        public String getUnitOfMeasure() { return unitOfMeasure; }
        public void setUnitOfMeasure(String unitOfMeasure) { this.unitOfMeasure = unitOfMeasure; }
        public Integer getMinimumThreshold() { return minimumThreshold; }
        public void setMinimumThreshold(Integer minimumThreshold) { this.minimumThreshold = minimumThreshold; }
        public Integer getReorderQuantity() { return reorderQuantity; }
        public void setReorderQuantity(Integer reorderQuantity) { this.reorderQuantity = reorderQuantity; }
        public LocalDate getExpiryDate() { return expiryDate; }
        public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }
        public String getSupplierName() { return supplierName; }
        public void setSupplierName(String supplierName) { this.supplierName = supplierName; }
        public String getSupplierContact() { return supplierContact; }
        public void setSupplierContact(String supplierContact) { this.supplierContact = supplierContact; }
        public String getBatchNumber() { return batchNumber; }
        public void setBatchNumber(String batchNumber) { this.batchNumber = batchNumber; }
        public String getLocationName() { return locationName; }
        public void setLocationName(String locationName) { this.locationName = locationName; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }

    public static class StockMovementRequest {
        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "Quantity must be at least 1")
        private Integer quantity;
        private Integer wardId;
        private String referenceCode;
        private String batchNumber;
        private LocalDate expiryDate;
        private String notes;

        public Integer getQuantity() { return quantity; }
        public void setQuantity(Integer quantity) { this.quantity = quantity; }
        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public String getReferenceCode() { return referenceCode; }
        public void setReferenceCode(String referenceCode) { this.referenceCode = referenceCode; }
        public String getBatchNumber() { return batchNumber; }
        public void setBatchNumber(String batchNumber) { this.batchNumber = batchNumber; }
        public LocalDate getExpiryDate() { return expiryDate; }
        public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }

    public static class ItemResponse {
        private Long itemId;
        private String itemCode;
        private String itemName;
        private InventoryCategory category;
        private Integer wardId;
        private String wardName;
        private Integer currentStock;
        private String unitOfMeasure;
        private Integer minimumThreshold;
        private Integer reorderQuantity;
        private InventoryStatus status;
        private LocalDateTime lastRestockedAt;
        private LocalDate expiryDate;
        private Boolean expiringSoon;
        private Boolean expired;
        private String supplierName;
        private String supplierContact;
        private String batchNumber;
        private String locationName;
        private String notes;
        private LocalDateTime updatedAt;

        public Long getItemId() { return itemId; }
        public void setItemId(Long itemId) { this.itemId = itemId; }
        public String getItemCode() { return itemCode; }
        public void setItemCode(String itemCode) { this.itemCode = itemCode; }
        public String getItemName() { return itemName; }
        public void setItemName(String itemName) { this.itemName = itemName; }
        public InventoryCategory getCategory() { return category; }
        public void setCategory(InventoryCategory category) { this.category = category; }
        public Integer getWardId() { return wardId; }
        public void setWardId(Integer wardId) { this.wardId = wardId; }
        public String getWardName() { return wardName; }
        public void setWardName(String wardName) { this.wardName = wardName; }
        public Integer getCurrentStock() { return currentStock; }
        public void setCurrentStock(Integer currentStock) { this.currentStock = currentStock; }
        public String getUnitOfMeasure() { return unitOfMeasure; }
        public void setUnitOfMeasure(String unitOfMeasure) { this.unitOfMeasure = unitOfMeasure; }
        public Integer getMinimumThreshold() { return minimumThreshold; }
        public void setMinimumThreshold(Integer minimumThreshold) { this.minimumThreshold = minimumThreshold; }
        public Integer getReorderQuantity() { return reorderQuantity; }
        public void setReorderQuantity(Integer reorderQuantity) { this.reorderQuantity = reorderQuantity; }
        public InventoryStatus getStatus() { return status; }
        public void setStatus(InventoryStatus status) { this.status = status; }
        public LocalDateTime getLastRestockedAt() { return lastRestockedAt; }
        public void setLastRestockedAt(LocalDateTime lastRestockedAt) { this.lastRestockedAt = lastRestockedAt; }
        public LocalDate getExpiryDate() { return expiryDate; }
        public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }
        public Boolean getExpiringSoon() { return expiringSoon; }
        public void setExpiringSoon(Boolean expiringSoon) { this.expiringSoon = expiringSoon; }
        public Boolean getExpired() { return expired; }
        public void setExpired(Boolean expired) { this.expired = expired; }
        public String getSupplierName() { return supplierName; }
        public void setSupplierName(String supplierName) { this.supplierName = supplierName; }
        public String getSupplierContact() { return supplierContact; }
        public void setSupplierContact(String supplierContact) { this.supplierContact = supplierContact; }
        public String getBatchNumber() { return batchNumber; }
        public void setBatchNumber(String batchNumber) { this.batchNumber = batchNumber; }
        public String getLocationName() { return locationName; }
        public void setLocationName(String locationName) { this.locationName = locationName; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
        public LocalDateTime getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    }

    public static class TransactionResponse {
        private Long transactionId;
        private Long itemId;
        private String itemCode;
        private String itemName;
        private String transactionType;
        private Integer quantityChange;
        private Integer stockBefore;
        private Integer stockAfter;
        private String wardName;
        private String referenceCode;
        private String performedByName;
        private String notes;
        private LocalDateTime transactionAt;

        public Long getTransactionId() { return transactionId; }
        public void setTransactionId(Long transactionId) { this.transactionId = transactionId; }
        public Long getItemId() { return itemId; }
        public void setItemId(Long itemId) { this.itemId = itemId; }
        public String getItemCode() { return itemCode; }
        public void setItemCode(String itemCode) { this.itemCode = itemCode; }
        public String getItemName() { return itemName; }
        public void setItemName(String itemName) { this.itemName = itemName; }
        public String getTransactionType() { return transactionType; }
        public void setTransactionType(String transactionType) { this.transactionType = transactionType; }
        public Integer getQuantityChange() { return quantityChange; }
        public void setQuantityChange(Integer quantityChange) { this.quantityChange = quantityChange; }
        public Integer getStockBefore() { return stockBefore; }
        public void setStockBefore(Integer stockBefore) { this.stockBefore = stockBefore; }
        public Integer getStockAfter() { return stockAfter; }
        public void setStockAfter(Integer stockAfter) { this.stockAfter = stockAfter; }
        public String getWardName() { return wardName; }
        public void setWardName(String wardName) { this.wardName = wardName; }
        public String getReferenceCode() { return referenceCode; }
        public void setReferenceCode(String referenceCode) { this.referenceCode = referenceCode; }
        public String getPerformedByName() { return performedByName; }
        public void setPerformedByName(String performedByName) { this.performedByName = performedByName; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
        public LocalDateTime getTransactionAt() { return transactionAt; }
        public void setTransactionAt(LocalDateTime transactionAt) { this.transactionAt = transactionAt; }
    }
}
