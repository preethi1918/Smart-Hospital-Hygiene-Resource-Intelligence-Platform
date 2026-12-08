package com.smarthospital.repository;

import com.smarthospital.model.InventoryTransaction;
import com.smarthospital.model.enums.InventoryTransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, Long> {
    List<InventoryTransaction> findAllByOrderByTransactionAtDesc();
    List<InventoryTransaction> findByInventory_ItemIdOrderByTransactionAtDesc(Long itemId);
    List<InventoryTransaction> findByTransactionTypeOrderByTransactionAtDesc(InventoryTransactionType type);
    List<InventoryTransaction> findByWard_WardIdOrderByTransactionAtDesc(Integer wardId);
    List<InventoryTransaction> findByTransactionAtBetweenOrderByTransactionAtDesc(LocalDateTime start, LocalDateTime end);
}
