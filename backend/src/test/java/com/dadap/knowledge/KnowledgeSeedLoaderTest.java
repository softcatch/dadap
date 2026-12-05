package com.dadap.knowledge;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.dadap.common.Category;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.DigestUtils;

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
        Files.writeString(dir.resolve("c.md"), "<!-- category: SHIPPING -->\n본문");

        run("sk-test");

        verify(service).register(eq("반품 안내"), eq(Category.RETURN), eq("https://x.kr/a"), anyString());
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
    @DisplayName("해시가 같으면 건너뛰고, 바뀌면 새로 등록한 뒤 옛 문서를 지운다")
    void syncByHash() throws Exception {
        Files.writeString(dir.resolve("a.md"), "# 문서\n본문");
        KnowledgeDoc old = new KnowledgeDoc();
        old.id = 5L;
        old.title = "문서";
        old.seedFile = "a.md";
        old.hash = DigestUtils.md5DigestAsHex((KnowledgeSeedLoader.INDEX_VERSION + "# 문서\n본문").getBytes(StandardCharsets.UTF_8));
        when(repo.findAll()).thenReturn(List.of(old));
        run("sk-test");
        verify(service, never()).register(anyString(), any(), any(), anyString());

        Files.writeString(dir.resolve("a.md"), "# 문서\n바뀐 본문");
        run("sk-test");
        var order = inOrder(service);
        order.verify(service).register(eq("문서"), any(), any(), anyString());
        order.verify(service).delete(5L);
    }

    @Test
    @DisplayName("조각 방식 버전이 바뀌면 파일이 그대로여도 다시 등록한다")
    void reindexOnVersionChange() throws Exception {
        Files.writeString(dir.resolve("a.md"), "# 문서\n본문");
        KnowledgeDoc old = new KnowledgeDoc();
        old.id = 5L;
        old.title = "문서";
        old.seedFile = "a.md";
        old.hash = DigestUtils.md5DigestAsHex("# 문서\n본문".getBytes(StandardCharsets.UTF_8));   // 예시 문의 전(버전 없음)
        when(repo.findAll()).thenReturn(List.of(old));
        run("sk-test");
        verify(service).register(eq("문서"), any(), any(), anyString());
        verify(service).delete(5L);
    }

    @Test
    @DisplayName("가상 정책은 등록하지 않고, 예전에 등록한 것도 지운다")
    void dropsFiction() throws Exception {
        Files.writeString(dir.resolve("04.md"), "# 다답몰 운영정책\n<!-- source: (가상) | fetched: 2026-11-27 -->\n가상 쇼핑몰 정책.\n\n## 배송\n오후 2시까지 결제하면 당일 출고.\n");   // 실제 04 파일은 로컬 전용
        KnowledgeDoc old = new KnowledgeDoc();
        old.id = 4L;
        old.title = "다답몰 운영정책";
        old.sourceUrl = "(가상)";
        when(repo.findAll()).thenReturn(List.of(old));
        run("sk-test");
        verify(service).delete(4L);
        verify(service, never()).register(anyString(), any(), any(), anyString());
    }

    @Test
    @DisplayName("임베딩이 실패해도 앱은 뜬다")
    void survivesFailure() throws Exception {
        Files.writeString(dir.resolve("a.md"), "# 문서\n본문");
        when(service.register(anyString(), any(), any(), anyString())).thenThrow(new IllegalStateException("x"));
        run("sk-test");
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
