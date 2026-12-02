package com.dadap.order;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {
    List<CustomerOrder> findByCustomerOrderByOrderedOnDescIdDesc(String customer);

    Optional<CustomerOrder> findByIdAndCustomer(Long id, String customer);
}
