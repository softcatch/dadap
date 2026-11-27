package com.dadap.knowledge;

import com.dadap.common.Category;
import java.io.IOException;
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

/** 시작 시 knowledge_doc가 비어 있으면 시드 폴더의 .md를 전부 등록한다. 형식: `# 제목` + `<!-- source: .. | category: .. -->`. */
@Component
public class KnowledgeSeedLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeSeedLoader.class);
    private static final Pattern TITLE = Pattern.compile("(?m)^#\\s+(.+)$");
    private static final Pattern SOURCE = Pattern.compile("source:\\s*([^|\\s]+)");
    private static final Pattern CATEGORY = Pattern.compile("category:\\s*([A-Z]+)");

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

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (!Files.isDirectory(dir) || repo.count() > 0) return;
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.toString().endsWith(".md") && !p.getFileName().toString().equals("sample-inquiries.md"))
                .sorted().toList();
        }
        if (files.isEmpty()) return;
        if ("missing".equals(apiKey)) {
            log.warn("OPENAI_API_KEY가 없어 지식창고 시드 {}건을 건너뜁니다", files.size());
            return;
        }
        for (Path f : files) {
            String text = Files.readString(f);
            String title = find(TITLE, text, f.getFileName().toString().replaceFirst("\\.md$", ""));
            String c = find(CATEGORY, text, null);
            Category category = Stream.of(Category.values()).filter(v -> v.name().equals(c)).findFirst().orElse(null);
            var doc = service.register(title, category, find(SOURCE, text, null), text);
            log.info("지식창고 시드 등록: {} ({}조각)", doc.title, doc.chunkCount);
        }
    }

    private static String find(Pattern p, String text, String fallback) {
        Matcher m = p.matcher(text);
        return m.find() ? m.group(1).strip() : fallback;
    }
}
