package com.dadap.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RegexMaskerTest {

    private final RegexMasker masker = new RegexMasker();

    @ParameterizedTest(name = "{0} → {1}")
    @DisplayName("개인정보 하나를 자리표시자로 바꾸고 count는 1")
    @CsvSource(delimiter = '|', value = {
        "010-1234-5678|[전화번호]",
        "010 1234 5678|[전화번호]",
        "010.1234.5678|[전화번호]",
        "+82 10-1234-5678|[전화번호]",
        "02-1234-5678|[전화번호]",
        "021234567|[전화번호]",
        "(02) 1234-5678|[전화번호]",
        "031-123-4567|[전화번호]",
        "070-1234-5678|[전화번호]",
        "0507-1234-5678|[전화번호]",
        "01012345678|[전화번호]",
        "011-123-4567|[전화번호]",
        "0161234567|[전화번호]",
        "hong.gil+cs@mail.example.co.kr|[이메일]",
        "900101-1234567|[주민번호]",
        "9001014234567|[주민번호]",
        "1234-5678-9012-3456|[카드번호]",
        "1234 5678 9012 3456|[카드번호]",
        "1234567890123456|[카드번호]"})
    void masksEach(String pii, String placeholder) {
        Masked m = masker.mask("연락처 " + pii + " 입니다");
        assertThat(m.text()).isEqualTo("연락처 " + placeholder + " 입니다");
        assertThat(m.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("주문번호 20261126-004821은 그대로 둔다")
    void keepsOrderNumber() {
        Masked m = masker.mask("주문번호 20261126-004821 배송 언제 오나요?");
        assertThat(m.text()).isEqualTo("주문번호 20261126-004821 배송 언제 오나요?");
        assertThat(m.count()).isZero();
    }

    @ParameterizedTest
    @DisplayName("대표번호·주문번호·상품번호·날짜·금액·품번은 그대로 둔다")
    @CsvSource(delimiter = '|', value = {"1800-5402", "1588-8899", "20261126-021234567", "20261126-004821", "8472530106",
        "2026-12-01", "6,000원", "FAN-STAND3Z-SW", "XU100557-21020A"})
    void keeps(String text) {
        assertThat(masker.mask(text)).isEqualTo(new Masked(text, 0));
    }

    @Test
    @DisplayName("주문번호·전화·이메일이 섞인 문장은 전화·이메일만 바꾼다")
    void mixedSentence() {
        Masked m = masker.mask("주문 20261126-004821 건, 010-9876-5432 또는 a@b.com 으로 연락 주세요");
        assertThat(m.text()).isEqualTo("주문 20261126-004821 건, [전화번호] 또는 [이메일] 으로 연락 주세요");
        assertThat(m.count()).isEqualTo(2);
    }

    @ParameterizedTest
    @DisplayName("더 긴 숫자열 안의 일부는 건드리지 않는다")
    @CsvSource({"12345678901234567", "99001011234567", "201012345678", "010123456789012"})
    void ignoresInsideLongerDigits(String digits) {
        Masked m = masker.mask("번호 " + digits);
        assertThat(m.text()).isEqualTo("번호 " + digits);
        assertThat(m.count()).isZero();
    }

    @Test
    @DisplayName("구분자가 섞인 카드번호는 카드로 보지 않는다")
    void mixedSeparatorCard() {
        assertThat(masker.mask("1234-5678 9012-3456").text()).doesNotContain("[카드번호]");
    }

    @Test
    @DisplayName("빈 문자열은 그대로, count 0")
    void empty() {
        assertThat(masker.mask("")).isEqualTo(new Masked("", 0));
    }
}
