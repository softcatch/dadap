package com.dadap.store;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** knowledge/stores/&lt;code&gt;.md 한 파일을 읽은 결과. 표 한 행이 한 조각이다. */
record StoreDoc(String code, String name, List<ProductRow> products) {

    record ProductRow(String model, String kind, String askItems, String sku) {}

    /** 제목(section)별로 나눈 본문. 표는 rows(머리글 포함), 나머지 줄은 paragraphs. */
    record Section(String title, List<List<List<String>>> tables, List<String> paragraphs) {}

    private static final Pattern SKU = Pattern.compile("(?:products/|· )(\\d{6,})");

    static StoreDoc parse(String code, String text) {
        List<Section> sections = sections(text);
        String name = sections.getFirst().title().replaceFirst("\\s*상품과 상담 (정책|안내)$", "");
        List<ProductRow> products = new ArrayList<>();
        for (Section s : sections) {
            for (List<List<String>> t : s.tables()) {
                if (!t.getFirst().getFirst().startsWith("모델명 또는 모델 코드")) continue;
                for (List<String> r : t.subList(1, t.size())) {
                    var m = SKU.matcher(r.getLast());
                    products.add(new ProductRow(plain(r.get(0)), plain(r.get(1)), plain(r.get(2)), m.find() ? m.group(1) : null));
                }
            }
        }
        return new StoreDoc(code, name, products);
    }

    static List<Section> sections(String text) {
        List<Section> out = new ArrayList<>();
        Section cur = null;
        List<List<String>> table = null;
        for (String raw : text.replace("\r\n", "\n").split("\n")) {
            String line = raw.strip();
            if (line.startsWith("#")) {
                cur = new Section(line.replaceFirst("^#+\\s*", ""), new ArrayList<>(), new ArrayList<>());
                out.add(cur);
                table = null;
            } else if (cur == null || line.isEmpty()) {
                table = null;
            } else if (line.startsWith("|")) {
                List<String> cells = cells(line);
                if (table == null) cur.tables().add(table = new ArrayList<>());
                if (!cells.stream().allMatch(c -> c.matches(":?-{3,}:?"))) table.add(cells);
                if (cells.size() != table.getFirst().size())
                    throw new IllegalArgumentException("표의 칸 수가 다릅니다: " + line);
            } else {
                table = null;
                cur.paragraphs().add(line);
            }
        }
        if (out.isEmpty()) throw new IllegalArgumentException("제목이 없습니다");
        return out;
    }

    private static List<String> cells(String line) {
        String body = line.replaceFirst("^\\|", "").replaceFirst("\\|$", "");
        List<String> out = new ArrayList<>();
        for (String c : body.split("\\|", -1)) out.add(c.strip());
        return out;
    }

    /** [글](주소) → 글, 강조 기호 제거. */
    static String plain(String s) {
        return s.replaceAll("\\[([^]]+)]\\([^)]*\\)", "$1").replace("**", "").replace("`", "").strip();
    }
}
