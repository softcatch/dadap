package com.dadap.ai;

import java.util.List;
import java.util.Optional;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** 법령·분쟁해결기준 벡터 검색(임베딩 호출 1회). */
@Component
public class LawSearch {
    private final VectorStore vectorStore;

    public LawSearch(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    public List<Evidence> find(String maskedText) {
        return vectorStore.similaritySearch(SearchRequest.builder().query(maskedText).topK(4).build()).stream()
                .map(d -> new Evidence(null, meta(d, "title"), meta(d, "section"), d.getText(), meta(d, "url"), meta(d, "title"), meta(d, "checkedOn")))
                .toList();
    }

    /** OracleVectorStore는 metadata 값을 OracleJsonValue로 돌려준다(toString = JSON 텍스트). JSON으로 풀어 일반 문자열로 바꾼다.
     *  메모리 VectorStore(검색 Eval)는 일반 문자열 그대로 준다. */
    static String meta(Document d, String key) {
        return Optional.ofNullable(d.getMetadata().get(key))
                .map(v -> v instanceof String s ? s : String.valueOf(JsonMapper.shared().readValue(v.toString(), Object.class)))
                .filter(v -> !v.isBlank()).orElse(null);
    }
}
