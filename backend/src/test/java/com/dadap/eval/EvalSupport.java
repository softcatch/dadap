package com.dadap.eval;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.vectorstore.SimpleVectorStore;

/** 검색 Eval 공용: 실제 OpenAI 모델, 근거 문서 01~05 색인, 정답표 읽기. */
final class EvalSupport {

    static final Path KNOWLEDGE = Path.of("../knowledge");
    static final Path RESULTS = KNOWLEDGE.resolve("eval/results");
    /** 예시 문의를 고정한 색인. 처음 한 번 만들어 저장하고, 검색 방식만 바꿔 비교할 때 다시 쓴다. */
    static final Path INDEX = Path.of("build/eval/index-questions.json");
    static final Pattern TITLE = Pattern.compile("(?m)^#\\s+(.+)$");

    record Index(SimpleVectorStore store, Map<String, String> prefix, int chunks) {}

    /** 정답표 한 행: 번호 | 샘플 문의 | 답변 예시 | 초안 기준 | 정답 근거 */
    record Row(int no, String question, String criteria) {}

    private EvalSupport() {}

    static String label() {
        return System.getenv().getOrDefault("DADAP_EVAL_LABEL", "run");
    }

    /** 운영과 같은 모델(application.yml의 OPENAI_CHAT_MODEL 기본값). */
    static ChatClient.Builder chat() {
        return ChatClient.builder(OpenAiChatModel.builder().options(OpenAiChatOptions.builder().apiKey(System.getenv("OPENAI_API_KEY"))
            .model(System.getenv().getOrDefault("OPENAI_CHAT_MODEL", "gpt-6-luna")).build()).build());
    }

    /** 시드와 같은 방식으로 실제 KnowledgeService가 조각·예시 문의를 만든다. cache가 있으면 그 색인을 다시 쓴다(예시 문의를 고정하고 검색 방식만 비교할 때). */
    static Index index(Path cache) throws IOException {
        return index(cache, new OpenAiService(chat()));
    }

    /** ai = 조각마다 예시 문의를 만드는 쪽. 후보 비교(CandidateEvalTest)에서 지시문을 갈아 끼운다. */
    static Index index(Path cache, com.dadap.ai.AiService ai) throws IOException {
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
        var knowledge = new KnowledgeService(repo, store, ai);
        boolean cached = cache != null && Files.exists(cache);
        if (cached) store.load(cache.toFile());

        Map<String, String> prefix = new LinkedHashMap<>();   // 문서 제목 → 파일 번호(01~05)
        int chunks = 0;
        try (Stream<Path> s = Files.list(KNOWLEDGE)) {
            for (Path f : s.filter(p -> p.getFileName().toString().matches("0\\d-.*\\.md")).sorted().toList()) {
                String text = Files.readString(f);
                Matcher t = TITLE.matcher(text);
                String title = t.find() ? t.group(1).strip() : f.getFileName().toString();
                prefix.put(title, f.getFileName().toString().substring(0, 2));
                if (!cached) chunks += knowledge.register(title, null, null, text).chunkCount;
            }
        }
        if (cached) chunks = store.similaritySearch(org.springframework.ai.vectorstore.SearchRequest.builder().query("반품").topK(1000).build()).size();
        if (cache != null && !cached) {
            Files.createDirectories(cache.getParent());
            store.save(cache.toFile());
        }
        return new Index(store, prefix, chunks);
    }

    static List<Row> answerKey() throws IOException {
        var rows = new ArrayList<Row>();
        for (String line : Files.readAllLines(KNOWLEDGE.resolve("eval/eval-answer-key.md"))) {
            if (!line.matches("^\\| \\d+ \\|.*")) continue;
            String[] c = line.split("\\|");
            rows.add(new Row(Integer.parseInt(c[1].strip()), c[2].strip(), c[4].strip()));
        }
        return rows;
    }
}
