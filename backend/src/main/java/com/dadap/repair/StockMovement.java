package com.dadap.repair;

import jakarta.persistence.*;
import java.time.Instant;

/** 입출고 이력. 입고는 +(requestId), 수리 사용은 -(repairId). 지우거나 고치지 않는다. */
@Entity
@Table(name = "stock_movement")
public class StockMovement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false) @JoinColumn(name = "part_id") public Part part;
    @Column(nullable = false) public int delta;
    public Long repairId;
    @Column(unique = true, length = 64) public String requestId;
    @Column(nullable = false, length = 50) public String actor;
    @Column(nullable = false) public Instant createdAt = Instant.now();

    static StockMovement of(Part part, int delta, Long repairId, String requestId, String actor) {
        StockMovement m = new StockMovement();
        m.part = part;
        m.delta = delta;
        m.repairId = repairId;
        m.requestId = requestId;
        m.actor = actor;
        return m;
    }
}
