package com.dadap.ai;

import java.util.List;

/** 근거만 써서 답변 초안을 만든다. LLM은 한 번만 부르고, 실패하면 RuntimeException. */
public interface AiService {
    AiResult draft(String maskedText, String product, List<Evidence> evidence);
}
