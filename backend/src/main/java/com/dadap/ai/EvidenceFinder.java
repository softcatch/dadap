package com.dadap.ai;

import com.dadap.store.PolicyRepository;
import com.dadap.store.Product;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** RAG의 찾기: 정책은 SQL로 전부, 법령은 벡터 상위 4건. 벡터가 실패하면 정책만으로 간다. */
@Component
public class EvidenceFinder {
    private static final Logger log = LoggerFactory.getLogger(EvidenceFinder.class);

    private final PolicyRepository policies;
    private final LawSearch laws;

    public EvidenceFinder(PolicyRepository policies, LawSearch laws) {
        this.policies = policies;
        this.laws = laws;
    }

    /** @param product 상품 연결 전 옛 문의는 null */
    public List<Evidence> find(Product product, String maskedText) {
        List<Evidence> out = new ArrayList<>();
        if (product != null) policies.findForNaverOrder(product).forEach(p ->
                out.add(new Evidence(p.code, p.topic, p.variant, p.text, p.source.url, p.source.screen, p.source.checkedOn.toString())));
        try {
            out.addAll(laws.find(maskedText));
        } catch (RuntimeException e) {
            log.warn("법령 검색 실패 → 정책만 사용: {}", e.getClass().getSimpleName());
        }
        return out;
    }
}
