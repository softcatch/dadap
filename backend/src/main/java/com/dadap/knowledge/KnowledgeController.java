package com.dadap.knowledge;

import com.dadap.common.Category;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** 계약: docs/overview.md §5 F4, §6. 권한(ADMIN)은 SecurityConfig. */
@RestController
@RequestMapping("/api/admin/knowledge")
public class KnowledgeController {

    private static final long MAX_BYTES = 1024 * 1024;

    private final KnowledgeService service;

    public KnowledgeController(KnowledgeService service) {
        this.service = service;
    }

    @GetMapping
    List<KnowledgeDoc> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    KnowledgeDoc upload(@RequestParam MultipartFile file, @RequestParam String title,
                        @RequestParam(required = false) Category category,
                        @RequestParam(required = false) String sourceUrl) throws IOException {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        if (!name.endsWith(".md") && !name.endsWith(".txt")) throw bad(".md 또는 .txt 파일만 올릴 수 있습니다");
        if (file.getSize() > MAX_BYTES) throw bad("파일은 1MB 이하만 올릴 수 있습니다");
        if (title.isBlank() || title.length() > 200) throw bad("제목은 1~200자로 입력해 주세요");
        if (sourceUrl != null && sourceUrl.length() > 500) throw bad("출처 URL은 500자 이하로 입력해 주세요");
        String text = new String(file.getBytes(), StandardCharsets.UTF_8);
        if (text.isBlank()) throw bad("빈 파일은 올릴 수 없습니다");
        return service.register(title.strip(), category, sourceUrl == null || sourceUrl.isBlank() ? null : sourceUrl.strip(), text);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable long id) {
        service.delete(id);
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
