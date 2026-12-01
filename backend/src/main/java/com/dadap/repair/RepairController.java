package com.dadap.repair;

import com.dadap.repair.RepairViews.PartView;
import com.dadap.repair.RepairViews.RepairView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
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

    /** 보류는 저장된 뒤에 409로 알린다(서비스 안에서 예외를 던지면 보류 상태까지 되돌아간다). */
    @PostMapping("/repairs/{id}/complete")
    RepairView complete(Authentication auth, @PathVariable long id) {
        RepairView r = service.complete(id, auth.getName());
        if (r.status() == Repair.Status.WAITING_PART)
            throw RepairService.error(HttpStatus.CONFLICT, "재고가 없어 완료를 보류했습니다");
        return r;
    }

    @GetMapping("/parts")
    List<PartView> parts() {
        return service.parts();
    }
}
