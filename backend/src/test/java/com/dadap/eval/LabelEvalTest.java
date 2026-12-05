package com.dadap.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dadap.ai.AiService;
import com.dadap.ai.Evidence;
import com.dadap.ai.LawSearch;
import com.dadap.knowledge.KnowledgeDoc;
import com.dadap.knowledge.KnowledgeDocRepository;
import com.dadap.knowledge.KnowledgeService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.document.Document;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;

/**
 * 라벨 효과 확인: 개선 전 조각에서 라벨을 빼고 같은 정답표·채점(nDCG@4 5:1)·검색(LawSearch 상위 4개)으로 잰다.
 * - all    지금 그대로: 본문 앞 "[문서 제목 > 섹션 제목]" + 꼬리표(docId·title·section·url·checkedOn)도 임베딩
 * - nohead 본문 앞 제목 줄만 뺌(꼬리표는 임베딩)
 * - none   제목 줄도 빼고 꼬리표도 임베딩하지 않음(본문만)
 * LLM이 쓰는 글이 없어 같은 변형은 몇 번을 재도 같은 값이 나온다(임베딩만 30문항 + 조각 66개).
 * 실행: DADAP_EVAL=1 DADAP_EVAL_LABELS=nohead ./gradlew test --tests '*LabelEvalTest' --rerun
 * 결과: knowledge/eval/results/retrieval-labels-{변형}.md
 */
@EnabledIfEnvironmentVariable(named = "DADAP_EVAL", matches = "1")
class LabelEvalTest {

    static final Path KNOWLEDGE = Path.of("../knowledge");
    static final Pattern TITLE = Pattern.compile("(?m)^#\\s+(.+)$");
    static final Pattern ROW = Pattern.compile("(?m)^\\| (\\d+) \\| ([^|]+) \\|");

    @Test
    @SuppressWarnings("unchecked")
    void measure() throws IOException {
        String labels = System.getenv().getOrDefault("DADAP_EVAL_LABELS", "all");
        assertThat(labels).isIn("all", "nohead", "none");

        // 실제 KnowledgeService가 만든 조각을 그대로 받아 둔다(여기서는 임베딩하지 않음)
        var captured = new ArrayList<Document>();
        VectorStore capture = mock(VectorStore.class);
        doAnswer(inv -> captured.addAll((List<Document>) inv.getArgument(0))).when(capture).add(any());
        var repo = mock(KnowledgeDocRepository.class);
        var ids = new AtomicLong();
        when(repo.saveAndFlush(any())).thenAnswer(inv -> {
            KnowledgeDoc d = inv.getArgument(0);
            d.id = ids.incrementAndGet();
            return d;
        });
        var knowledge = new KnowledgeService(repo, capture, mock(AiService.class));   // 예시 문의 없음(개선 전 조각)
        Map<String, String> prefix = new LinkedHashMap<>();
        try (Stream<Path> s = Files.list(KNOWLEDGE)) {
            for (Path f : s.filter(p -> p.getFileName().toString().matches("0\\d-.*\\.md")).sorted().toList()) {
                String text = Files.readString(f);
                Matcher t = TITLE.matcher(text);
                String title = t.find() ? t.group(1).strip() : f.getFileName().toString();
                prefix.put(title, f.getFileName().toString().substring(0, 2));
                knowledge.register(title, null, null, text);
            }
        }

        var embedding = OpenAiEmbeddingModel.builder()
            .options(OpenAiEmbeddingOptions.builder().apiKey(System.getenv("OPENAI_API_KEY")).model("text-embedding-3-small").build())
            .metadataMode("none".equals(labels) ? MetadataMode.NONE : MetadataMode.EMBED)
            .build();
        var store = SimpleVectorStore.builder(embedding).build();
        store.add(captured.stream().map(d -> new Document("all".equals(labels) ? d.getText() : d.getText().substring(d.getText().indexOf('\n') + 1),
            new HashMap<>(d.getMetadata()))).toList());

        var search = new LawSearch(store);
        Matcher m = ROW.matcher(Files.readString(KNOWLEDGE.resolve("eval/eval-answer-key.md")));
        var rows = new ArrayList<String>();
        int hits = 0;
        double rr = 0, ndcg = 0;
        while (m.find()) {
            int no = Integer.parseInt(m.group(1));
            Map<String, Integer> grade = RetrievalEvalTest.grades(RetrievalEvalTest.TRUTH.get(no));
            List<Evidence> top = search.find(m.group(2).strip());
            int rank = 0;
            var gains = new ArrayList<Integer>();
            var got = new ArrayList<String>();
            var seen = new HashSet<String>();
            for (int i = 0; i < top.size(); i++) {
                String key = prefix.get(top.get(i).title()) + " " + top.get(i).section();
                int g = seen.add(key) ? grade.getOrDefault(key, 0) : 0;
                gains.add(g);
                got.add(key + " (" + g + ")");
                if (rank == 0 && g == RetrievalEvalTest.PRIMARY) rank = i + 1;
            }
            double score = RetrievalEvalTest.dcg(gains) / RetrievalEvalTest.dcg(grade.values().stream().sorted(Comparator.reverseOrder()).limit(4).toList());
            ndcg += score;
            if (rank > 0) {
                hits++;
                rr += 1.0 / rank;
            }
            rows.add("| %d | %s | %.2f | %s |".formatted(no, rank == 0 ? "✗" : rank, score, String.join("<br>", got)));
        }
        assertThat(rows).hasSize(30);

        String summary = "nDCG@4 %.3f · Hit@4 %d/30 (%.1f%%) · MRR %.3f · 조각 %d개".formatted(ndcg / 30, hits, 100.0 * hits / 30, rr / 30, captured.size());
        Path out = KNOWLEDGE.resolve("eval/results/retrieval-labels-" + labels + ".md");
        Files.writeString(out, "# 라벨 효과 — " + labels + "\n\n" + summary + "\n\n| 번호 | 순위 | nDCG@4 | 상위 4개 (점수) |\n|---|---|---|---|\n"
            + String.join("\n", rows) + "\n");
        System.out.println("[label-eval] " + labels + ": " + summary);
    }
}
