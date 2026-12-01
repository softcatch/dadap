package com.dadap.store;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PolicyRepository extends JpaRepository<Policy, Long> {

    /** 네이버에서 산 이 상품에 적용되는 정책 전부: 네이버 공통 + 스토어 공통 + 이 모델. 공식몰 조건은 뺀다. */
    @Query("""
            select p from Policy p join fetch p.source
            where p.active = true and p.channel <> com.dadap.store.Policy.Channel.OFFICIAL_MALL
              and (p.store is null or (p.store = :#{#product.store} and (p.appliesAll = true or :product member of p.products)))
            order by p.code""")
    List<Policy> findForNaverOrder(Product product);
}
