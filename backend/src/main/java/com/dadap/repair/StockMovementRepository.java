package com.dadap.repair;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    Optional<StockMovement> findByRequestId(String requestId);
}
