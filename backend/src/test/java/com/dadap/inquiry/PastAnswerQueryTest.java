package com.dadap.inquiry;

import static org.assertj.core.api.Assertions.assertThat;

import com.dadap.store.Product;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

/** 이슈 #1 회귀 방지: 과거 답변이 쌓여도 초안 근거 조회는 3행만 읽는다. */
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class PastAnswerQueryTest extends InquiryTestBase {
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManagerFactory emf;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate tx;

    @Test
    @DisplayName("같은 상품 답변이 300건이어도 엔티티는 3건만 올리고, (상품, 상태, 답변 시각) 인덱스가 있다")
    void readsThreeRowsByIndex() {
        Product fan = product("FAN 1");
        List<Inquiry> rows = new ArrayList<>();
        Instant now = Instant.now();
        for (int n = 0; n < 300; n++) {
            Inquiry i = new Inquiry();
            i.customer = "history-" + n;
            i.product = fan;
            i.content = "옛 문의 " + n;
            i.status = InquiryStatus.ANSWERED;
            i.answer = "옛 답변 " + n;
            i.answeredAt = now.minusSeconds(n * 60L);
            rows.add(i);
        }
        repo.saveAll(rows);

        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        List<Inquiry> found = tx.execute(s -> {
            em.clear();
            stats.clear();
            return repo.findTop3ByProductIdAndStatusOrderByAnsweredAtDesc(fan.id, InquiryStatus.ANSWERED);
        });
        assertThat(found).extracting(i -> i.answer).containsExactly("옛 답변 0", "옛 답변 1", "옛 답변 2");
        assertThat(stats.getEntityStatistics(Inquiry.class.getName()).getLoadCount()).isEqualTo(3);   // 고치기 전: 300

        // 실행계획은 테스트 DB처럼 작은 표에서는 full scan이 더 싸서 검증할 수 없다 — 인덱스 정의를 확인하고, 계획은 110만 건 DB에서 본다
        // TIMESTAMP WITH TIME ZONE 열은 Oracle이 SYS_EXTRACT_UTC(열) 숨은 식으로 색인한다(식은 LONG이라 따로 읽는다)
        assertThat(jdbc.queryForList("select column_name from user_ind_columns where index_name = 'IX_INQUIRY_PRODUCT_ANSWERED' order by column_position", String.class))
                .startsWith("PRODUCT_ID", "STATUS").hasSize(3);
        assertThat(jdbc.queryForList("select column_expression from user_ind_expressions where index_name = 'IX_INQUIRY_PRODUCT_ANSWERED' and column_position = 3", String.class))
                .singleElement().asString().contains("ANSWERED_AT");
    }
}
