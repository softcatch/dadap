package com.dadap.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class KpiTest extends InquiryTestBase {
    @Autowired MeterRegistry meters;

    private long drafts(String result) {
        return meters.timer("dadap.draft", "result", result).count();
    }

    @Test
    @DisplayName("O4: 초안 성공·실패를 나눠 세고, 확정하면 접수 → 확정 시간을 남긴다")
    void kpi() throws Exception {
        long ok = drafts("success"), fail = drafts("failure");
        create(body("반품 되나요?"));
        create(body("FAIL 문의"));
        assertThat(drafts("success")).isEqualTo(ok + 1);
        assertThat(drafts("failure")).isEqualTo(fail + 1);

        var confirm = meters.timer("dadap.confirm");
        long n = confirm.count();
        double total = confirm.totalTime(TimeUnit.SECONDS);
        long id = save("customer1", "한 시간 전 문의", InquiryStatus.NEEDS_REVIEW, Instant.now().minusSeconds(3600)).id;
        mvc.perform(post("/api/admin/inquiries/" + id + "/answer").with(AGENT).contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"답\"}"))
                .andExpect(status().isOk());
        assertThat(confirm.count()).isEqualTo(n + 1);
        assertThat(confirm.totalTime(TimeUnit.SECONDS) - total).isBetween(3600.0, 3700.0);
    }
}
