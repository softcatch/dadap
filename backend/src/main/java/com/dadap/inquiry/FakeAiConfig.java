package com.dadap.inquiry;

import com.dadap.ai.AiResult;
import com.dadap.ai.AiService;
import com.dadap.ai.Citation;
import com.dadap.ai.Evidence;
import com.dadap.ai.LawSearch;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

/**
 * OpenAI를 부르지 않는 가짜 AI (프로필 fake-ai). LLM과 임베딩만 가짜이고 마스킹·정책 조회는 진짜다.
 * 본문에 "FAIL" → 예외. 부하테스트에서는 dadap.fake-ai.delay로 실제 LLM 지연을 흉내 낸다.
 */
@Configuration
@Profile("fake-ai")
class FakeAiConfig {

    @Bean @Primary
    AiService fakeAiService(@Value("${dadap.fake-ai.delay:0ms}") Duration delay) {
        return new AiService() {   // 람다가 아니어야 테스트에서 호출을 엿볼 수 있다
            @Override
            public AiResult draft(String text, String product, String order, List<Evidence> evidence) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                if (text.contains("FAIL")) throw new IllegalStateException("가짜 AI 실패 (본문에 FAIL)");
                if (evidence.isEmpty()) return new AiResult("확인 후 안내드리겠습니다.", List.of(), "fake", delay.toMillis());
                return new AiResult("문의 주셔서 감사합니다. 확인 후 안내드리겠습니다[1].",
                        List.of(Citation.of(1, evidence.getFirst())), "fake", delay.toMillis());
            }

            @Override
            public String questions(String chunk) {
                return "";
            }
        };
    }

    @Bean @Primary
    LawSearch fakeLawSearch() {
        return new LawSearch(null) {
            @Override
            public List<Evidence> find(String maskedText) {
                return List.of();
            }
        };
    }
}
