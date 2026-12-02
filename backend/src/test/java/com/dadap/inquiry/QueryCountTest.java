package com.dadap.inquiry;

import static org.assertj.core.api.Assertions.assertThat;

import com.dadap.store.Product;
import com.dadap.store.ProductRepository;
import com.dadap.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** 문의 목록이 상품 수만큼 SQL을 더 보내지 않는지(N+1) 센다. */
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class QueryCountTest extends IntegrationTest {
    @Autowired InquiryRepository inquiries;
    @Autowired ProductRepository products;
    @Autowired EntityManagerFactory emf;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;

    @Test
    @DisplayName("상품이 모두 다른 문의 목록도 문의 1번 + 상품·스토어 1번 (상품 수와 무관)")
    void noNPlusOne() {
        String customer = "count-" + System.nanoTime();
        List<Product> all = products.findAll();
        for (Product p : all) {
            Inquiry i = new Inquiry();
            i.customer = customer; i.product = p; i.storeId = p.store.id; i.content = customer; i.status = InquiryStatus.NEEDS_REVIEW;
            inquiries.save(i);
        }
        assertThat(all).hasSizeGreaterThan(2);   // 고치기 전: 1 + 상품 수
        assertThat(count(() -> inquiries.findByCustomerOrderByCreatedAtDesc(customer))).isEqualTo(2);
        assertThat(count(() -> inquiries.search(null, customer, PageRequest.of(0, 50)).getContent())).isEqualTo(2);
    }

    private long count(Supplier<List<Inquiry>> query) {
        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        return tx.execute(s -> {
            em.clear();
            stats.clear();
            query.get().forEach(i -> i.product.store.name.length());   // 화면이 쓰는 값까지 읽는다
            return stats.getPrepareStatementCount();
        });
    }
}
