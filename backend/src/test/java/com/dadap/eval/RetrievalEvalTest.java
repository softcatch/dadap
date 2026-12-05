package com.dadap.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dadap.ai.Evidence;
import com.dadap.ai.LawSearch;
import com.dadap.ai.OpenAiService;
import com.dadap.knowledge.KnowledgeDoc;
import com.dadap.knowledge.KnowledgeDocRepository;
import com.dadap.knowledge.KnowledgeService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;

/**
 * 검색 Eval: 정답표 30문항 → 실제 KnowledgeService 조각 → 실제 LawSearch(topK=4) → 정답 근거가 상위 4개에 몇 위로 오나.
 * - nDCG@4(선형): 주된 근거 5점·보조 근거 1점·나머지 0점, 순위 할인 log2(순위+1). 사이킷런 ndcg_score와 같은 선형 이득.
 *   5점인 이유: 주된 근거가 4위(5 ÷ log2 5 = 2.15)여도 보조 근거 3개가 1~3위(1 + 0.63 + 0.5 = 2.13)인 것보다 높게.
 * - Hit@4·MRR: 주된 근거 중 하나라도 4칸 안에 있나, 가장 높이 나온 주된 근거 순위의 역수.
 * 임베딩 + 조각마다 예시 문의 LLM 1회(색인할 때만, 문의마다 부르지 않는다). DB 대신 메모리 VectorStore — 코사인 유사도라 Oracle(COSINE)과 순위가 같다.
 * 실행: DADAP_EVAL=1 DADAP_EVAL_LABEL=baseline ./gradlew test --tests '*RetrievalEvalTest' --rerun
 * 결과: knowledge/eval/results/retrieval-{label}.md
 */
@EnabledIfEnvironmentVariable(named = "DADAP_EVAL", matches = "1")
class RetrievalEvalTest {

    static final Path KNOWLEDGE = Path.of("../knowledge");
    static final int PRIMARY = 5, SECONDARY = 1;

    /** 정답표 '정답 근거' 칸을 "주된 근거 + … | 보조 근거 + …"로 옮긴 것. 근거는 "파일 번호 + ## 제목" 그대로. */
    static final Map<Integer, String> TRUTH = Map.ofEntries(
        Map.entry(1, "04 배송 — 출고 시점 + 04 배송 — 택배사와 배송 기간 | "),
        Map.entry(2, "04 배송 — 송장 조회가 안 될 때 | "),
        Map.entry(3, "01 제18조(청약철회등의 효과) 제1항~제2항 — 반환과 3영업일 내 환급 | 05 제157조(기간의 기산점) — 첫날은 세지 않는다 + 04 반품·환불 — 환불 처리 기간"),
        Map.entry(4, "01 제17조(청약철회등) 제3항~제6항 — 표시·광고와 다른 경우 등 + 01 제18조(청약철회등의 효과) 제1항~제2항 — 반환과 3영업일 내 환급 + 01 제18조(청약철회등의 효과) 제8항~제11항 — 반환 비용 부담 | 04 반품·환불 — 신청 기간 + 04 반품·환불 — 반품 배송비 + 04 반품·환불 — 환불 처리 기간"),
        Map.entry(5, "01 제17조(청약철회등) 제1항 — 청약철회 기간 + 01 제17조(청약철회등) 제2항 — 청약철회가 제한되는 경우 | 04 반품·환불 — 신청 기간 + 04 반품·환불 — 반품이 안 되는 경우"),
        Map.entry(6, "01 제17조(청약철회등) 제2항 — 청약철회가 제한되는 경우 + 01 제17조(청약철회등) 제3항~제6항 — 표시·광고와 다른 경우 등 | "),
        Map.entry(7, "01 제17조(청약철회등) 제3항~제6항 — 표시·광고와 다른 경우 등 | "),
        Map.entry(8, "01 제18조(청약철회등의 효과) 제8항~제11항 — 반환 비용 부담 | 04 반품·환불 — 반품 배송비"),
        Map.entry(9, "01 제13조(신원 및 거래조건에 대한 정보의 제공) 제2항·제5항 | 04 반품·환불 — 반품이 안 되는 경우"),
        Map.entry(10, "02 품목별 해결기준 — 의복류 + 02 품목별 해결기준 — 의복류 교환·환급 원칙 | 04 상품 — 불량·오배송 접수"),
        Map.entry(11, "02 품목별 해결기준 — 의복류 + 02 품목별 해결기준 — 의복류 교환·환급 원칙 | 04 상품 — 불량·오배송 접수"),
        Map.entry(12, "02 품목별 해결기준 — 전자제품, 사무용기기 (구입 직후·품질보증기간 내 하자) | 02 소비자기본법 시행령 제8조(소비자분쟁해결기준)·제9조(소비자분쟁해결기준의 적용) + 04 상품 — 불량·오배송 접수"),
        Map.entry(13, "02 품목별 해결기준 — 전자제품, 사무용기기 (구입 직후·품질보증기간 내 하자) | 02 소비자기본법 시행령 제8조(소비자분쟁해결기준)·제9조(소비자분쟁해결기준의 적용) + 04 상품 — 불량·오배송 접수"),
        Map.entry(14, "02 일반적 소비자분쟁해결기준 1. 수리·교환·환급 또는 배상의 기준 | 02 일반적 소비자분쟁해결기준 1. 수리·교환·환급 또는 배상의 기준"),
        Map.entry(15, "02 일반적 소비자분쟁해결기준 1. 라~바. 교환·할인상품 교환·환급금액 | 02 일반적 소비자분쟁해결기준 1. 라~바. 교환·할인상품 교환·환급금액"),
        Map.entry(16, "02 품목별 해결기준 — 전자제품, 사무용기기 (운송·설치 중 피해) | "),
        Map.entry(17, "03 제16조(청약철회 등의 효과) | 01 제18조(청약철회등의 효과) 제3항~제7항 — 신용카드 등 결제 취소 + 04 반품·환불 — 환불 처리 기간"),
        Map.entry(18, "03 제11조(지급방법) | 04 결제 — 결제 수단"),
        Map.entry(19, "03 제12조(수신확인통지․구매신청 변경 및 취소) | 04 반품·환불 — 상품·옵션 변경(출고 전)"),
        Map.entry(20, "03 제13조(재화 등의 공급) | 02 품목별 해결기준 — 인터넷쇼핑몰업"),
        Map.entry(21, "03 제23조(분쟁해결) | "),
        Map.entry(22, "03 제7조(회원 탈퇴 및 자격 상실 등) | 04 회원 — 회원 탈퇴"),
        Map.entry(23, "03 제19조(회원의 ID 및 비밀번호에 대한 의무) | 04 회원 — 비밀번호 찾기와 변경"),
        Map.entry(24, "04 배송 — 도서산간·제주 추가 배송비 + 04 배송 — 배송비와 무료배송 기준 | "),
        Map.entry(25, "04 배송 — 배송지 변경 | "),
        Map.entry(26, "04 결제 — 이중 결제·결제 오류 | 04 반품·환불 — 환불 처리 기간"),
        Map.entry(27, "04 결제 — 결제 취소와 부분 취소 | "),
        Map.entry(28, "04 기타 — 쿠폰 | "),
        Map.entry(29, "04 상품 — 사이즈·색상 교환 | "),
        Map.entry(30, "04 배송 — 송장 조회가 안 될 때 | "));

    /** 근거("01 제목") → 점수. 같은 섹션이 주된·보조 둘 다면 주된 점수. */
    static Map<String, Integer> grades(String truth) {
        String[] part = truth.split("\\|", -1);
        Map<String, Integer> g = new LinkedHashMap<>();
        for (String k : part[1].split(" \\+ ")) if (!k.isBlank()) g.put(k.strip(), SECONDARY);
        for (String k : part[0].split(" \\+ ")) if (!k.isBlank()) g.put(k.strip(), PRIMARY);
        return g;
    }

    static double dcg(List<Integer> gains) {
        double sum = 0;
        for (int i = 0; i < gains.size(); i++) sum += gains.get(i) / (Math.log(i + 2) / Math.log(2));
        return sum;
    }

    static final Pattern ROW = Pattern.compile("(?m)^\\| (\\d+) \\| ([^|]+) \\|");
    static final Pattern TITLE = Pattern.compile("(?m)^#\\s+(.+)$");

    /** 운영과 같은 모델(application.yml의 OPENAI_CHAT_MODEL 기본값). */
    static OpenAiChatModel chatModel() {
        return OpenAiChatModel.builder().options(OpenAiChatOptions.builder().apiKey(System.getenv("OPENAI_API_KEY"))
            .model(System.getenv().getOrDefault("OPENAI_CHAT_MODEL", "gpt-6-luna")).build()).build();
    }

    @Test
    void measure() throws IOException {
        var embedding = OpenAiEmbeddingModel.builder()
            .options(OpenAiEmbeddingOptions.builder().apiKey(System.getenv("OPENAI_API_KEY")).model("text-embedding-3-small").build())
            .build();
        var store = SimpleVectorStore.builder(embedding).build();
        var repo = mock(KnowledgeDocRepository.class);
        var ids = new AtomicLong();
        when(repo.saveAndFlush(any())).thenAnswer(inv -> {
            KnowledgeDoc d = inv.getArgument(0);
            d.id = ids.incrementAndGet();
            return d;
        });
        var knowledge = new KnowledgeService(repo, store, new OpenAiService(ChatClient.builder(chatModel())));

        // 문서 제목 → 파일 번호(01~05). 시드와 같은 방식으로 등록한다
        Map<String, String> prefix = new LinkedHashMap<>();
        int chunks = 0;
        try (Stream<Path> s = Files.list(KNOWLEDGE)) {
            for (Path f : s.filter(p -> p.getFileName().toString().matches("0\\d-.*\\.md")).sorted().toList()) {
                String text = Files.readString(f);
                Matcher t = TITLE.matcher(text);
                String title = t.find() ? t.group(1).strip() : f.getFileName().toString();
                prefix.put(title, f.getFileName().toString().substring(0, 2));
                chunks += knowledge.register(title, null, null, text).chunkCount;
            }
        }
        assertThat(prefix.values()).contains("01", "02", "03", "04", "05");

        var search = new LawSearch(store);
        Matcher m = ROW.matcher(Files.readString(KNOWLEDGE.resolve("eval/eval-answer-key.md")));
        var rows = new ArrayList<String>();
        int hits = 0;
        double rr = 0;
        double ndcg = 0;
        while (m.find()) {
            int no = Integer.parseInt(m.group(1));
            Map<String, Integer> grade = grades(TRUTH.get(no));
            List<Evidence> top = search.find(m.group(2).strip());
            // 상위 20개와 유사도(코사인) — 검색 결과 조각의 점수 표시와 4칸 밖 원인 분류에 쓴다
            List<Document> wide = store.similaritySearch(SearchRequest.builder().query(m.group(2).strip()).topK(20).build());
            var similarity = new java.util.HashMap<String, Double>();
            for (Document d : wide) similarity.putIfAbsent(d.getText(), d.getScore());
            int rank = 0;
            var got = new ArrayList<String>();
            var gains = new ArrayList<Integer>();
            var seen = new java.util.HashSet<String>();
            for (int i = 0; i < top.size(); i++) {
                Evidence e = top.get(i);
                String key = prefix.get(e.title()) + " " + e.section();
                int g = seen.add(key) ? grade.getOrDefault(key, 0) : 0;   // 같은 섹션의 두 번째 조각은 점수 없음
                gains.add(g);
                got.add("%s (%d · %.3f)".formatted(key, g, similarity.getOrDefault(e.text(), Double.NaN)));
                if (rank == 0 && g == PRIMARY) rank = i + 1;
            }
            List<Integer> ideal = grade.values().stream().sorted(java.util.Comparator.reverseOrder()).limit(4).toList();
            double score = dcg(gains) / dcg(ideal);
            ndcg += score;
            // 원인 분류용: 4칸 밖이면 주된 근거가 전체에서 몇 위인지(20위까지)
            int full = 0;
            for (int i = 0; i < wide.size() && full == 0; i++) {
                Document d = wide.get(i);
                if (grade.getOrDefault(prefix.get((String) d.getMetadata().get("title")) + " " + d.getMetadata().get("section"), 0) == PRIMARY) full = i + 1;
            }
            if (rank > 0) {
                hits++;
                rr += 1.0 / rank;
            }
            String primary = String.join("<br>", grade.entrySet().stream().filter(x -> x.getValue() == PRIMARY).map(Map.Entry::getKey).toList());
            rows.add("| %d | %s | %s | %s | %.2f | %s |".formatted(no, primary, rank == 0 ? "✗" : rank, full == 0 ? "20위 밖" : full, score, String.join("<br>", got)));
        }
        assertThat(rows).hasSize(TRUTH.size());

        String label = System.getenv().getOrDefault("DADAP_EVAL_LABEL", "run");
        String summary = "nDCG@4 %.3f · Hit@4 %d/%d (%.1f%%) · MRR %.3f · 조각 %d개".formatted(ndcg / rows.size(), hits, rows.size(), 100.0 * hits / rows.size(), rr / rows.size(), chunks);
        Path out = KNOWLEDGE.resolve("eval/results/retrieval-" + label + ".md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, "# 검색 Eval — " + label + "\n\n" + summary + "\n\n| 번호 | 주된 근거 | 순위 | 전체 순위 | nDCG@4 | 상위 4개 (점수 · 유사도) |\n|---|---|---|---|---|---|\n"
            + String.join("\n", rows) + "\n");
        // 원인 분석용: 조각마다 붙은 예시 문의
        var qs = new StringBuilder("# 예시 문의 — " + label + "\n");
        store.similaritySearch(SearchRequest.builder().query("반품").topK(1000).build()).stream()
            .sorted(java.util.Comparator.comparing(d -> prefix.get((String) d.getMetadata().get("title")) + d.getMetadata().get("section")))
            .forEach(d -> qs.append("\n## ").append(prefix.get((String) d.getMetadata().get("title"))).append(' ').append(d.getMetadata().get("section"))
                .append('\n').append(d.getMetadata().getOrDefault("questions", "")).append('\n'));
        Files.writeString(out.resolveSibling("questions-" + label + ".md"), qs);
        System.out.println("[retrieval-eval] " + label + ": " + summary);
    }
}
