package com.dadap.repair;

import com.dadap.inquiry.Inquiry;
import jakarta.persistence.*;
import java.time.Instant;

/** 확정된 문의에서 시작한 수리. 문의 1건당 1건. */
@Entity
@Table(name = "repair")
public class Repair {
    public enum Status { RECEIVED, WAITING_PART, COMPLETED }

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @OneToOne(optional = false, fetch = FetchType.EAGER) @JoinColumn(name = "inquiry_id", unique = true) public Inquiry inquiry;
    @ManyToOne(optional = false, fetch = FetchType.EAGER) @JoinColumn(name = "part_id") public Part part;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public Status status = Status.RECEIVED;
    @Column(length = 50) public String completedBy;
    public Instant completedAt;
    @Column(nullable = false) public Instant createdAt = Instant.now();
}
