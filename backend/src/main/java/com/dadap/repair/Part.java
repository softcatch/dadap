package com.dadap.repair;

import com.dadap.store.Store;
import jakarta.persistence.*;
import org.hibernate.annotations.Check;

/** 스토어의 수리 부품. qty는 항상 STOCK_MOVEMENT 합계와 같아야 한다. */
@Entity
@Table(name = "part", uniqueConstraints = @UniqueConstraint(columnNames = {"store_id", "name"}))
@Check(name = "ck_part_qty", constraints = "qty >= 0")
public class Part {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false, fetch = FetchType.EAGER) @JoinColumn(name = "store_id") public Store store;
    @Column(nullable = false, length = 100) public String name;
    @Column(nullable = false) public int qty;
}
