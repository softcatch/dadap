package com.dadap.knowledge;

import com.dadap.common.Category;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

/** 시드 폴더의 .md를 벡터로 맞춘다. 형식: `# 제목` + `<!-- source: .. | category: .. | fetched: .. -->`. */
@Component
public class KnowledgeSeedLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeSeedLoader.class);
    private static final Pattern TITLE = Pattern.compile("(?m)^#\\s+(.+)$");
    private static final Pattern SOURCE = Pattern.compile("source:\\s*([^|\\s]+)");
    private static final Pattern CATEGORY = Pattern.compile("category:\\s*([A-Z]+)");

    private static final String FICTION = "(가상)";
    /** 조각 만드는 방식이 바뀌면 올린다 — 파일이 그대로여도 다시 등록된다. v2: 예시 문의 (이슈 #2) */
    static final String INDEX_VERSION = "v2-questions\n";

    private final KnowledgeDocRepository repo;
    private final KnowledgeService service;
    private final Path dir;
    private final String apiKey;

    public KnowledgeSeedLoader(KnowledgeDocRepository repo, KnowledgeService service,
                               @Value("${dadap.knowledge-seed-dir}") Path dir,
                               @Value("${spring.ai.openai.api-key}") String apiKey) {
        this.repo = repo;
        this.service = service;
        this.dir = dir;
        this.apiKey = apiKey;
    }

    /** 파일 해시가 바뀐 것만 다시 등록한다. 실패해도 앱은 뜬다(정책만으로 답변 가능). */
    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!Files.isDirectory(dir)) return;
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.toString().endsWith(".md") && !p.getFileName().toString().equals("sample-inquiries.md"))
                .sorted().toList();
        }
        if (files.isEmpty()) return;
        if ("missing".equals(apiKey)) {
            log.warn("OPENAI_API_KEY가 없어 근거 문서 시드 {}건을 건너뜁니다", files.size());
            return;
        }
        try {
            List<KnowledgeDoc> existing = repo.findAll();
            for (KnowledgeDoc d : existing) if (FICTION.equals(d.sourceUrl)) service.delete(d.id);   // 예전에 등록한 가상 정책
            for (Path f : files) sync(f.getFileName().toString(), Files.readString(f), existing);
        } catch (RuntimeException e) {
            log.error("근거 문서 시드를 중단합니다: {}", e.getClass().getSimpleName());
        }
    }

    private void sync(String file, String text, List<KnowledgeDoc> existing) {
        String source = find(SOURCE, text, null);
        if (FICTION.equals(source)) return;   // 가상 정책은 실제 스토어 답변에 섞이면 안 된다
        String hash = DigestUtils.md5DigestAsHex((INDEX_VERSION + text).getBytes(StandardCharsets.UTF_8));
        String title = find(TITLE, text, file.replaceFirst("\\.md$", ""));
        // seedFile이 없는 옛 자동 등록 문서는 제목으로 찾는다
        List<KnowledgeDoc> old = existing.stream()
            .filter(d -> file.equals(d.seedFile) || (d.seedFile == null && title.equals(d.title))).toList();
        if (old.stream().anyMatch(d -> hash.equals(d.hash))) return;
        String c = find(CATEGORY, text, null);
        Category category = Stream.of(Category.values()).filter(v -> v.name().equals(c)).findFirst().orElse(null);
        KnowledgeDoc doc = service.register(title, category, source, text);
        doc.seedFile = file;
        doc.hash = hash;
        repo.save(doc);
        for (KnowledgeDoc d : old) service.delete(d.id);   // 새 조각을 넣은 뒤에 지워 빈 틈을 없앤다
        log.info("근거 문서 시드 등록: {} ({}조각)", doc.title, doc.chunkCount);
    }

    private static String find(Pattern p, String text, String fallback) {
        Matcher m = p.matcher(text);
        return m.find() ? m.group(1).strip() : fallback;
    }
}
