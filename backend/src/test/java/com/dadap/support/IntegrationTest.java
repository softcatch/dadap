package com.dadap.support;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.oracle.OracleContainer;

/**
 * 통합 테스트 공용 설정. Oracle 컨테이너는 static 하나를 모든 테스트 클래스가 재사용한다(JVM 종료 시 Ryuk가 정리).
 * AI는 fake-ai 프로필, 마스킹은 실제 RegexMasker.
 * OpenAI 키는 강제로 "missing" — 근거 문서 시드가 실제 임베딩을 부르지 않게 한다.
 */
@SpringBootTest(properties = {"management.server.port=-1", "spring.ai.openai.api-key=missing", "dadap.knowledge-seed-dir=src/test/resources/knowledge"})
@AutoConfigureMockMvc
@ActiveProfiles("fake-ai")
public abstract class IntegrationTest {

    @ServiceConnection
    static final OracleContainer ORACLE = new OracleContainer("gvenzl/oracle-free:23-slim");

    static {
        ORACLE.start();
    }

    @Autowired
    protected MockMvc mvc;
}
