package com.dadap.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** 근거 문서 계층형 검색(임베딩 호출 1회). 자식 문장 상위 50개를 청크로 묶고(가장 가까운 자식 점수), 같은 문서는 최대 2개씩 청크 4개를 고른다. */
@Component
public class LawSearch {
    static final int TOP = 4, POOL = 50, PER_DOC = 2;

    private final VectorStore vectorStore;

    public LawSearch(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    // 긴 법령 청크는 벡터 하나로 만들면 핵심이 흐려져 7~20위로 밀리던 문제 → 작은 문장으로 찾고 청크 통째로 준다 (이슈 #6)
    // 50개인 이유: 한 청크의 자식들이 상위를 다 차지해도 청크 4개를 채울 수 있게
    public List<Evidence> find(String maskedText) {
        List<Evidence> out = new ArrayList<>(), rest = new ArrayList<>();
        var seen = new HashSet<String>();
        var perDoc = new HashMap<String, Integer>();
        for (Document d : vectorStore.similaritySearch(SearchRequest.builder().query(maskedText).topK(POOL).build())) {
            if (!seen.add(String.valueOf(meta(d, "chunk")))) continue;   // 결과가 점수순이라 처음 나온 자식이 그 청크의 점수
            var e = new Evidence(null, meta(d, "title"), meta(d, "section"), meta(d, "parent"), meta(d, "url"), meta(d, "title"), meta(d, "checkedOn"));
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
