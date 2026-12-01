package com.dadap.repair;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepairRepository extends JpaRepository<Repair, Long> {
    Optional<Repair> findByInquiryId(Long inquiryId);

    List<Repair> findAllByOrderByCreatedAtAsc();
}
