package com.dadap.inquiry;

import com.dadap.ai.AiResult;
import com.dadap.ai.AiService;
import com.dadap.ai.Citation;
import com.dadap.ai.Masked;
import com.dadap.ai.Masker;
import com.dadap.common.Category;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

/**
 * OpenAI 키 없이 돌리는 가짜 AI (프로필 fake-ai). 실제 구현(B)이 있어도 @Primary라 이쪽이 주입된다.
 * 본문에 "FAIL" → 예외, "애매" → confidence 0.4.
 */
@Configuration
@Profile("fake-ai")
class FakeAiConfig {

    @Bean @Primary
    Masker fakeMasker() {
        return text -> new Masked(text, 0);
    }

    @Bean @Primary
    AiService fakeAiService() {
        return (text, customerCategory) -> {
            if (text.contains("FAIL")) throw new IllegalStateException("가짜 AI 실패 (본문에 FAIL)");
            return new AiResult(customerCategory != null ? customerCategory : Category.ETC,
                    text.contains("애매") ? 0.4 : 0.9,
                    "문의 주셔서 감사합니다. 확인 후 안내드리겠습니다[1].",
                    List.of(new Citation(1, 0, "가짜 정책 문서", "가짜 조항", "가짜 근거 문장입니다.", 0.99)),
                    "fake", 0);
        };
    }
}
