package com.dadap.store;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {
    List<Product> findByStoreId(Long storeId);

    List<Product> findAllByOrderByStoreNameAscModelAsc();
}
