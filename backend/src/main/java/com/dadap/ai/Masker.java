package com.dadap.ai;

/** 개인정보 마스킹. 계약: docs/overview.md §8. 구현은 에이전트 B. */
public interface Masker {
    Masked mask(String text);
}
