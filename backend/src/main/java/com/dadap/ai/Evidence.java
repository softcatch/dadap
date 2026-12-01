package com.dadap.ai;

/** LLM에 줄 근거 한 조각. 정책은 code, 법령은 code=null. */
public record Evidence(String code, String title, String section, String text, String url, String screen, String checkedOn) {}
