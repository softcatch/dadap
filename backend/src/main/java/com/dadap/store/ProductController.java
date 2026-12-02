package com.dadap.store;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 고객이 상품 화면에서 문의를 시작할 때 쓰는 목록. */
@RestController
@RequestMapping("/api/products")
class ProductController {
    private final ProductRepository products;

    ProductController(ProductRepository products) {
        this.products = products;
    }

    record ProductView(Long id, Long storeId, String storeName, String model, String kind, String url) {}

    @GetMapping
    List<ProductView> list() {
        return products.findAllByOrderByStoreNameAscModelAsc().stream()
                .map(p -> new ProductView(p.id, p.store.id, p.store.name, p.model, p.kind, p.url)).toList();
    }
}
