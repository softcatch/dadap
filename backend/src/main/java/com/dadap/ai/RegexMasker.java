package com.dadap.ai;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 전화(휴대·유선)·이메일·주민번호·카드번호를 자리표시자로 바꾼다.
 * 숫자 앞뒤 경계를 둬서 주문번호(20261126-004821)와 대표번호(1800-5402)는 건드리지 않는다.
 */
@Component
public class RegexMasker implements Masker {

    private record Rule(Pattern pattern, String replacement) {}

    // 순서 중요: 긴 숫자(카드 16자리·주민 13자리)를 먼저 바꿔야 전화번호 규칙이 그 일부를 먹지 않는다
    private static final List<Rule> RULES = List.of(
        new Rule(Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+"), "[이메일]"),
        new Rule(Pattern.compile("(?<!\\d)\\d{4}([- ]?)\\d{4}\\1\\d{4}\\1\\d{4}(?!\\d)"), "[카드번호]"),
        new Rule(Pattern.compile("(?<!\\d)\\d{6}-?[1-4]\\d{6}(?!\\d)"), "[주민번호]"),
        // 국가번호가 붙으면 앞의 0이 없다: +82 10-1234-5678
        new Rule(Pattern.compile("\\+82[-. ]?0?(?:1[016789]|2|[3-6]\\d|70)[-. )]?\\d{3,4}[-. ]?\\d{4}(?!\\d)"), "[전화번호]"),
        new Rule(Pattern.compile("(?<![\\d-])01[016789][-. ]?\\d{3,4}[-. ]?\\d{4}(?!\\d)"), "[전화번호]"),
        // 유선: 02, 031~064, 070, 050x. 주문번호 뒷자리를 먹지 않게 앞에 '-'도 막는다
        new Rule(Pattern.compile("(?<![\\d-])\\(?0(?:2|[3-6]\\d|70|50\\d)[-. )]{0,2}\\d{3,4}[-. ]?\\d{4}(?!\\d)"), "[전화번호]"));

    @Override
    public Masked mask(String text) {
        int count = 0;
        for (Rule r : RULES) {
            var m = r.pattern.matcher(text);
            var sb = new StringBuilder();
            while (m.find()) {
                m.appendReplacement(sb, r.replacement);
                count++;
            }
            text = m.appendTail(sb).toString();
        }
        return new Masked(text, count);
    }
}
