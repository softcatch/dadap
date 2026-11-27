package com.dadap.knowledge;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dadap.common.Category;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KnowledgeSeedLoaderTest {

    /** 저장소 루트 knowledge/ (테스트 작업 폴더는 backend/) */
    private static final Path REAL = Path.of("..", "knowledge");

    @TempDir Path dir;
    private final KnowledgeDocRepository repo = mock(KnowledgeDocRepository.class);
    private final KnowledgeService service = mock(KnowledgeService.class);

    @BeforeEach
    void stubRegister() {
        when(service.register(anyString(), any(), any(), anyString())).thenReturn(new KnowledgeDoc());
    }

    private void run(String apiKey) throws Exception {
        new KnowledgeSeedLoader(repo, service, dir, apiKey).run(null);
    }

    @Test
    @DisplayName("머리말에서 제목·출처·카테고리를 읽고, 카테고리가 없거나 모르면 null, 제목이 없으면 파일명")
    void parsesHeader() throws Exception {
        Files.writeString(dir.resolve("a.md"), "# 반품 안내\n<!-- source: https://x.kr/a | category: RETURN | fetched: 2026-11-27 -->\n본문");
        Files.writeString(dir.resolve("b.md"), "# 운영정책\n<!-- source: (가상) | fetched: 2026-11-27 -->\n본문");
        Files.writeString(dir.resolve("c.md"), "<!-- category: SHIPPING -->\n본문");

        run("sk-test");

        verify(service).register(eq("반품 안내"), eq(Category.RETURN), eq("https://x.kr/a"), anyString());
        verify(service).register(eq("운영정책"), isNull(), eq("(가상)"), anyString());
        verify(service).register(eq("c"), isNull(), isNull(), anyString());
    }

    @Test
    @DisplayName("sample-inquiries.md와 .md가 아닌 파일은 등록하지 않는다")
    void skipsSamples() throws Exception {
        Files.writeString(dir.resolve("sample-inquiries.md"), "# 샘플 문의\n본문");
        Files.writeString(dir.resolve("note.txt"), "# 메모\n본문");
        Files.writeString(dir.resolve("a.md"), "# 문서\n본문");

        run("sk-test");

        verify(service).register(eq("문서"), any(), any(), anyString());
        verify(service, never()).register(eq("샘플 문의"), any(), any(), anyString());
        verify(service, never()).register(eq("메모"), any(), any(), anyString());
    }

    @Test
    @DisplayName("이미 문서가 있으면 건너뛴다")
    void skipsWhenNotEmpty() throws Exception {
        Files.writeString(dir.resolve("a.md"), "# 문서\n본문");
        when(repo.count()).thenReturn(1L);
        run("sk-test");
        verify(service, never()).register(anyString(), any(), any(), anyString());
    }

    @Test
    @DisplayName("API 키가 missing이면 건너뛴다")
    void skipsWithoutKey() throws Exception {
        Files.writeString(dir.resolve("a.md"), "# 문서\n본문");
        run("missing");
        verify(service, never()).register(anyString(), any(), any(), anyString());
    }

    @Test
    @DisplayName("실제 시드 파일(01-전자상거래법)의 제목·출처·카테고리를 읽는다")
    void parsesRealSeed() throws Exception {
        String name = "01-전자상거래법-청약철회.md";
        Files.copy(REAL.resolve(name), dir.resolve(name));

        run("sk-test");

        verify(service).register(eq("전자상거래 등에서의 소비자보호에 관한 법률 — 청약철회·공급·환급 조문 발췌"),
            eq(Category.RETURN), eq("https://www.law.go.kr/LSW/lsInfoP.do?lsiSeq=282793"), anyString());
    }
}
