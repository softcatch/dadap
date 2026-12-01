package com.dadap.repair;

import com.dadap.repair.RepairViews.PartView;
import com.dadap.repair.RepairViews.RepairView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** 권한은 SecurityConfig: 접수 = AGENT, 수리 목록 = TECH, 부품 조회 = AGENT·TECH. */
@RestController
@RequestMapping("/api")
class RepairController {
    private final RepairService service;

    RepairController(RepairService service) {
        this.service = service;
    }

    record ReceiveRequest(@NotNull(message = "교체할 부품을 선택해 주세요") Long partId) {}

    @PostMapping("/admin/inquiries/{id}/repair")
    @ResponseStatus(HttpStatus.CREATED)
    RepairView receive(@PathVariable long id, @Valid @RequestBody ReceiveRequest req) {
        return service.receive(id, req.partId());
    }

    @GetMapping("/repairs")
    List<RepairView> repairs() {
        return service.list();
    }

    @GetMapping("/parts")
    List<PartView> parts() {
        return service.parts();
    }
}
