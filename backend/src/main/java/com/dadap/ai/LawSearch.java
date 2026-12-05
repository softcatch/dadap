package com.dadap.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** 근거 문서 벡터 검색(임베딩 호출 1회). 유사도 상위 8개에서 같은 문서는 최대 2개씩, 4개를 고른다. */
@Component
public class LawSearch {
    static final int TOP = 4, POOL = 8, PER_DOC = 2;

    private final VectorStore vectorStore;

    public LawSearch(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    // 고객 말투로 쓴 운영정책(04) 조각이 같은 주제의 법령 조문을 4칸 밖으로 밀어내던 문제 (이슈 #2)
    public List<Evidence> find(String maskedText) {
        List<Evidence> out = new ArrayList<>(), rest = new ArrayList<>();
        var perDoc = new HashMap<String, Integer>();
        for (Document d : vectorStore.similaritySearch(SearchRequest.builder().query(maskedText).topK(POOL).build())) {
            var e = new Evidence(null, meta(d, "title"), meta(d, "section"), d.getText(), meta(d, "url"), meta(d, "title"), meta(d, "checkedOn"));
            (perDoc.merge(String.valueOf(e.title()), 1, Integer::sum) <= PER_DOC ? out : rest).add(e);
        }
        for (Evidence e : rest) if (out.size() < TOP) out.add(e);   // 문서 종류가 적으면 남은 자리는 순위대로 채운다
        return out.size() > TOP ? out.subList(0, TOP) : out;
    }

    /** OracleVectorStore는 metadata 값을 OracleJsonValue로 돌려준다(toString = JSON 텍스트). JSON으로 풀어 일반 문자열로 바꾼다.
     *  메모리 VectorStore(검색 Eval)는 일반 문자열 그대로 준다. */
    static String meta(Document d, String key) {
        return Optional.ofNullable(d.getMetadata().get(key))
                .map(v -> v instanceof String s ? s : String.valueOf(JsonMapper.shared().readValue(v.toString(), Object.class)))
                .filter(v -> !v.isBlank()).orElse(null);
    }
}
