package com.dadap.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;

class LawSearchTest {

    private final VectorStore store = mock(VectorStore.class);

    /** "A1" = 문서 A의 첫 조각. 유사도 순서대로 돌려준다. */
    private List<String> find(String... ranked) {
        when(store.similaritySearch(any(SearchRequest.class))).thenReturn(Stream.of(ranked)
            .map(r -> new Document(r, Map.of("title", r.substring(0, 1), "section", r))).toList());
        return new LawSearch(store).find("q").stream().map(Evidence::section).toList();
    }

    @Test
    @DisplayName("상위 8개에서 같은 문서는 최대 2개까지, 유사도 순서로 4개")
    void capsPerDoc() {
        assertThat(find("A1", "A2", "A3", "B1", "A4", "C1", "B2", "A5")).containsExactly("A1", "A2", "B1", "C1");
    }

    @Test
    @DisplayName("문서 종류가 적으면 남은 자리는 순위대로 채운다")
    void fillsWhenFewDocs() {
        assertThat(find("A1", "A2", "A3", "A4", "B1", "A5")).containsExactly("A1", "A2", "B1", "A3");
    }
}
