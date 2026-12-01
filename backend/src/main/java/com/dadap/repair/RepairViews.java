package com.dadap.repair;

import java.time.Instant;

public final class RepairViews {
    private RepairViews() {}

    public record RepairView(Long id, Long inquiryId, String storeName, String model, Long partId, String partName, Repair.Status status,
                             String completedBy, Instant completedAt, Instant createdAt) {
        public static RepairView of(Repair r) {
            var p = r.inquiry.product;
            return new RepairView(r.id, r.inquiry.id, r.part.store.name, p == null ? null : p.model, r.part.id, r.part.name, r.status,
                    r.completedBy, r.completedAt, r.createdAt);
        }
    }

    public record PartView(Long id, Long storeId, String storeName, String name, int qty) {
        static PartView of(Part p) {
            return new PartView(p.id, p.store.id, p.store.name, p.name, p.qty);
        }
    }
}
