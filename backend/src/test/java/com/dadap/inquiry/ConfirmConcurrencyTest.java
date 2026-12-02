package com.dadap.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** 상담원 여러 명이 같은 문의를 동시에 처리해도 답변은 하나만 확정된다. */
@TestPropertySource(properties = "dadap.fake-ai.delay=300ms")   // 초안 다시 만들기가 LLM을 기다리는 동안 확정이 끼어들게
class ConfirmConcurrencyTest extends InquiryTestBase {

    private Inquiry open() {
        Inquiry i = save("customer1", "날개가 부러졌어요", InquiryStatus.NEEDS_REVIEW, Instant.now());
        i.product = product("FAN 1");
        i.storeId = i.product.store.id;
        i.draft = "초안";
        return repo.save(i);
    }

    private int answer(long id, int agent) throws Exception {
        return mvc.perform(post("/api/admin/inquiries/" + id + "/answer").with(user("agent" + agent).roles("AGENT"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"상담원 " + agent + "의 답변\"}"))
                .andReturn().getResponse().getStatus();
    }

    @RepeatedTest(3)
    @DisplayName("같은 문의를 상담원 20명이 동시에 확정 → 1명만 200, 나머지 409, 저장된 답변은 그 1명의 것")
    void twentyAgents() throws Exception {
        long id = open().id;
        List<String> results = together(20, n -> () -> n + ":" + answer(id, n));
        List<String> ok = results.stream().filter(r -> r.endsWith(":200")).toList();
        System.out.println("CONFIRM 동시 확정 20 → " + count(results));
        assertThat(ok).hasSize(1);
        assertThat(results).allMatch(r -> r.endsWith(":200") || r.endsWith(":409"));
        Inquiry saved = repo.findById(id).orElseThrow();
        String winner = ok.getFirst().split(":")[0];
        assertThat(saved.answer).isEqualTo("상담원 " + winner + "의 답변");
        assertThat(saved.answeredBy).isEqualTo("agent" + winner);
    }

    @RepeatedTest(3)
    @DisplayName("초안을 다시 만드는 동안 확정하면, 확정이 남고 늦게 끝난 초안이 덮어쓰지 않는다")
    void redraftVsAnswer() throws Exception {
        long id = open().id;
        List<String> results = together(2, n -> n == 0
                ? () -> "redraft:" + mvc.perform(post("/api/admin/inquiries/" + id + "/redraft").with(AGENT)).andReturn().getResponse().getStatus()
                : () -> { Thread.sleep(100); return "answer:" + answer(id, 1); });
        System.out.println("CONFIRM 다시 만들기 중 확정 → " + results);
        Inquiry saved = repo.findById(id).orElseThrow();
        assertThat(results).contains("answer:200");
        assertThat(saved.status).isEqualTo(InquiryStatus.ANSWERED);
        assertThat(saved.answer).isEqualTo("상담원 1의 답변");
    }

    private static Map<String, Long> count(List<String> results) {
        return results.stream().collect(Collectors.groupingBy(r -> r.substring(r.indexOf(':') + 1), Collectors.counting()));
    }

    private static List<String> together(int n, IntFunction<Callable<String>> task) throws Exception {
        CyclicBarrier start = new CyclicBarrier(n);
        try (var pool = Executors.newFixedThreadPool(n)) {
            List<Future<String>> fs = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                Callable<String> t = task.apply(i);
                fs.add(pool.submit(() -> { start.await(); return t.call(); }));
            }
            List<String> out = new ArrayList<>();
            for (Future<String> f : fs) out.add(f.get());
            return out;
        }
    }
}
