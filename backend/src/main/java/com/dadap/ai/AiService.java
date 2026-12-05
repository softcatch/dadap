package com.dadap.ai;

import java.util.List;

/** 근거만 써서 답변 초안을 만든다. LLM은 한 번만 부르고, 실패하면 RuntimeException. */
public interface AiService {
    /** order = 주문 사실(주문일·수령일·경과일). null이면 구매 전 문의. */
    AiResult draft(String maskedText, String product, String order, List<Evidence> evidence);

    /** 근거 조각 하나로 답할 수 있는 고객 문의 예시(줄바꿈 구분). 검색용 임베딩에만 쓴다. */
    String questions(String chunk);
}
