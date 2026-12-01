package com.dadap.ai;

/** 초안이 인용한 근거. 상담원이 출처 화면과 확인일을 보고 판단한다. */
public record Citation(int no, String code, String title, String section, String snippet, String url, String screen, String checkedOn) {
    public static Citation of(int no, Evidence e) {
        return new Citation(no, e.code(), e.title(), e.section(), e.text().length() > 200 ? e.text().substring(0, 200) + "…" : e.text(),
                e.url(), e.screen(), e.checkedOn());
    }
}
