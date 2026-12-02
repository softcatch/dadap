package com.dadap.ai;

/** 초안이 인용한 근거. 카드에는 snippet(앞 200자), 펼치면 text(청크 전체). 상담원 화면에만 나간다. */
public record Citation(int no, String code, String title, String section, String snippet, String text, String url, String screen, String checkedOn) {
    public static Citation of(int no, Evidence e) {
        return new Citation(no, e.code(), e.title(), e.section(), e.text().length() > 200 ? e.text().substring(0, 200) + "…" : e.text(), e.text(),
                e.url(), e.screen(), e.checkedOn());
    }
}
