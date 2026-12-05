package com.dadap.knowledge;

import com.dadap.ai.AiService;
import com.dadap.common.Category;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** 문서 등록(조각내기 → 예시 문의 → VectorStore) · 목록 · 삭제. 조각 metadata: docId, title, section, url, checkedOn, questions. */
@Service
public class KnowledgeService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeService.class);

    private static final int MAX_CHUNK = 800;
    private static final Pattern FETCHED = Pattern.compile("fetched:\\s*(\\d{4}-\\d{2}-\\d{2})");

    private final KnowledgeDocRepository repo;
    private final VectorStore vectorStore;
    private final AiService ai;

    public KnowledgeService(KnowledgeDocRepository repo, VectorStore vectorStore, AiService ai) {
        this.repo = repo;
        this.vectorStore = vectorStore;
        this.ai = ai;
    }

    public List<KnowledgeDoc> list() {
        return repo.findAll(Sort.by(Sort.Direction.DESC, "id"));
    }

    @Transactional
    public KnowledgeDoc register(String title, Category category, String sourceUrl, String text) {
        var doc = new KnowledgeDoc();
        doc.title = title;
        doc.category = category;
        doc.sourceUrl = sourceUrl;
        var fetched = FETCHED.matcher(text);
        doc.checkedOn = fetched.find() ? fetched.group(1) : LocalDate.now().toString();   // 직접 올린 문서는 올린 날
        repo.saveAndFlush(doc);

        // 예시 문의는 metadata에 둔다 — 임베딩에는 들어가고(MetadataMode.EMBED) 초안 LLM에 주는 본문(getText)에는 안 들어간다
        // ponytail: 조각마다 LLM 1회를 공용 풀로 병렬 호출. 문서가 커져 호출이 몰리면 전용 풀·배치로
        List<Document> chunks = chunk(text, title).parallelStream().map(c -> {
            String body = "[" + title + " > " + c[0] + "]\n" + c[1];   // 조각만 봐도 어느 문서의 어느 조문인지 알 수 있게 제목을 앞에 붙인다
            // OracleVectorStore는 Long metadata를 조용히 버린다(String·Integer·Float·Double·Boolean만 저장) → int로 넣는다
            return new Document(body, Map.<String, Object>of("docId", doc.id.intValue(), "title", title, "section", c[0],
                    "url", sourceUrl == null ? "" : sourceUrl, "checkedOn", doc.checkedOn, "questions", questions(body)));
        }).toList();
        if (chunks.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "문서에 본문이 없습니다");
        vectorStore.add(chunks);
        doc.chunkCount = chunks.size();
        return doc;
    }

    /** 실패해도 등록은 계속한다 — 예시 문의 없이 본문만으로 검색된다. */
    private String questions(String chunk) {
        try {
            return java.util.Objects.requireNonNullElse(ai.questions(chunk), "");
        } catch (RuntimeException e) {
            log.warn("예시 문의 생성 실패 → 본문만 등록: {}", e.getClass().getSimpleName());
            return "";
        }
    }

    @Transactional
    public void delete(long id) {
        if (!repo.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "문서를 찾을 수 없습니다");
        vectorStore.delete("docId == " + id);
        repo.deleteById(id);
    }

    /** `#`/`##` 제목으로 섹션을 나누고, 800자를 넘으면 문단(빈 줄) 경계로 다시 나눈다. 반환: {섹션 제목, 본문}. */
    private static List<String[]> chunk(String text, String defaultSection) {
        List<String[]> out = new ArrayList<>();
        String section = defaultSection;
        var body = new StringBuilder();
        for (String line : text.replace("\r\n", "\n").split("\n")) {
            String t = line.strip();
            if (t.startsWith("<!--") && t.endsWith("-->")) continue;   // 출처 주석은 조각에 넣지 않는다
            if (t.startsWith("# ") || t.startsWith("## ")) {
                split(section, body.toString(), out);
                section = t.replaceFirst("^#+\\s*", "");
                body.setLength(0);
            } else {
                body.append(line).append('\n');
            }
        }
        split(section, body.toString(), out);
        return out;
    }

    // ponytail: 문단 하나가 800자를 넘으면 그 문단은 통째로 한 조각. 긴 문단이 흔해지면 문장 단위 분할 추가
    private static void split(String section, String body, List<String[]> out) {
        var cur = new StringBuilder();
        for (String para : body.strip().split("\n\\s*\n")) {
            if (para.isBlank()) continue;
            if (!cur.isEmpty() && cur.length() + para.length() + 2 > MAX_CHUNK) {
                out.add(new String[]{section, cur.toString()});
                cur.setLength(0);
            }
            if (!cur.isEmpty()) cur.append("\n\n");
            cur.append(para.strip());
        }
        if (!cur.isEmpty()) out.add(new String[]{section, cur.toString()});
    }
}
