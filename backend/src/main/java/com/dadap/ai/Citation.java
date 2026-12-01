package com.dadap.ai;

public record Citation(int no, String code, String title, String section, String snippet) {
    static Citation of(int no, Evidence e) {
        return new Citation(no, e.code(), e.title(), e.section(), e.text().length() > 200 ? e.text().substring(0, 200) : e.text());
    }
}
