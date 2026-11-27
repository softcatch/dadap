package com.dadap.ai;

import com.dadap.common.Category;

/** 분류 + RAG 답변 초안. 계약: docs/overview.md §8. 구현은 에이전트 B, 호출은 에이전트 A. */
public interface AiService {
    /** @param customerCategory 고객이 고른 유형(없으면 null). 실패 시 RuntimeException. */
    AiResult analyze(String maskedText, Category customerCategory);
}
