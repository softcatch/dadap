package com.dadap.repair;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PartRepository extends JpaRepository<Part, Long> {
    boolean existsByStoreIdAndName(Long storeId, String name);
}
