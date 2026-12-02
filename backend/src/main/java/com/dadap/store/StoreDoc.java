package com.dadap.store;

import com.dadap.store.Policy.Channel;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** knowledge/stores/*.md 한 파일을 읽은 결과. 표 한 행(또는 글 한 문단)이 한 조각이다. */
record StoreDoc(String code, String name, List<ProductRow> products, List<PolicyRow> policies) {

    record ProductRow(String model, String kind, String askItems, String sku) {}

    record SourceRef(String ref, String screen, LocalDate checkedOn, String url) {}

    /** models가 비었으면 스토어 전체. */
    record PolicyRow(String code, String topic, Channel channel, String variant, Set<String> models, String text, SourceRef source) {}

    record Section(String title, List<List<List<String>>> tables, List<String> paragraphs) {}

    private static final Pattern SKU = Pattern.compile("(?:products/|· )(\\d{6,})");
    private static final Pattern LINK = Pattern.compile("\\[([^]]+)]\\((https?://[^)\\s]+)\\)");
    private static final Pattern DATE = Pattern.compile("20\\d\\d-\\d\\d-\\d\\d");
    private static final Pattern CHECKED = Pattern.compile("확인일 (20\\d\\d-\\d\\d-\\d\\d)");
    private static final String BOTH = "두 모델";

    // ---- 스토어 파일 ----

    static StoreDoc parse(String code, String text) {
        return new Reader(code, text).store();
    }

    /** 상품 하나를 보충하는 파일(모델 표 없음). 첫 상품번호로 대상 상품을 찾는다. */
    static List<PolicyRow> parseSupplement(String code, String text, List<StoreDoc> stores) {
        var m = SKU.matcher(text);
        if (!m.find()) throw new IllegalArgumentException("대상 상품번호가 없습니다");
        String model = stores.stream().flatMap(s -> s.products().stream()).filter(p -> m.group(1).equals(p.sku()))
                .map(ProductRow::model).findFirst().orElseThrow(() -> new IllegalArgumentException("없는 상품번호입니다: " + m.group(1)));
        return new Reader(code, text).supplement(model, pageUrl(text, m.group(1)));
    }

    private static String pageUrl(String text, String sku) {
        var m = Pattern.compile("https?://\\S*?/products/" + sku).matcher(text);
        if (!m.find()) throw new IllegalArgumentException("상품 화면 주소가 없습니다: " + sku);
        return m.group();
    }

    /** README의 네이버 공통 절차(code · 내용 · 화면 · 확인일 · 출처). */
    static List<PolicyRow> parseCommon(String text) {
        List<PolicyRow> out = new ArrayList<>();
        for (Section s : sections(text)) for (List<List<String>> t : s.tables()) {
            if (!t.getFirst().equals(List.of("code", "내용", "화면", "확인일", "출처"))) continue;
            for (List<String> r : t.subList(1, t.size()))
                out.add(new PolicyRow(r.get(0), s.title(), Channel.NAVER, null, Set.of(), plain(r.get(1)),
                        new SourceRef(r.get(0), r.get(2), date(r.get(3)), r.get(4))));
        }
        return out;
    }

    private static final class Reader {
        final String code;
        final String prefix;
        final List<Section> sections;
        final List<ProductRow> products = new ArrayList<>();
        final List<PolicyRow> policies = new ArrayList<>();
        final Map<String, SourceRef> byRef = new HashMap<>();
        final Map<String, SourceRef> byUrl = new HashMap<>();
        final Optional<LocalDate> fileDate;

        Reader(String code, String text) {
            this.code = code;
            this.prefix = code.toUpperCase();
            this.sections = sections(text);
            var m = DATE.matcher(text);
            this.fileDate = m.find() ? Optional.of(LocalDate.parse(m.group())) : Optional.empty();
            for (Section s : sections) for (List<List<String>> t : s.tables()) {
                List<String> h = t.getFirst();
                if (h.equals(List.of("출처", "화면", "확인일", "URL")) || h.equals(List.of("번호", "화면 이름", "확인일", "출처 URL")))
                    for (List<String> r : t.subList(1, t.size())) {
                        SourceRef src = new SourceRef(r.get(0), r.get(1), date(r.get(2)), r.get(3));
                        byRef.put(src.ref(), src);
                        byUrl.putIfAbsent(src.url(), src);
                    }
            }
        }

        StoreDoc store() {
            String name = sections.getFirst().title().replaceFirst("\\s*상품과 상담 (정책|안내)$", "");
            for (Section s : sections) for (List<List<String>> t : s.tables())
                if (t.getFirst().getFirst().startsWith("모델명 또는 모델 코드"))
                    for (List<String> r : t.subList(1, t.size())) {
                        var m = SKU.matcher(r.getLast());
                        products.add(new ProductRow(plain(r.get(0)), plain(r.get(1)), plain(r.get(2)), m.find() ? m.group(1) : null));
                    }
            for (int i = 1; i < sections.size(); i++) {
                Section s = sections.get(i);
                if (s.title().matches(".*모델 \\d+개")) support(s);
                else if (s.title().equals("네이버 판매 화면 확인") || s.title().equals("네이버 대체 판매처 상세 확인")) naver(s);
                else if (s.title().equals("기존 확인 모델의 상세 정책")) detail(s);
                else if (!UNVERIFIED.contains(s.title())) prose(s, i);
            }
            return new StoreDoc(code, name, products, policies);
        }

        List<PolicyRow> supplement(String model, String pageUrl) {
            SourceRef page = new SourceRef(null, "네이버 상품 화면", fileDate.orElseThrow(() -> new IllegalArgumentException("확인일이 없습니다")), pageUrl);
            for (int i = 0; i < sections.size(); i++) {
                Section s = sections.get(i);
                for (List<List<String>> t : s.tables())
                    if (t.getFirst().equals(List.of("code", "text", "source_screen", "checked_on", "source_url")))
                        for (List<String> r : t.subList(1, t.size()))
                            policies.add(new PolicyRow(r.get(0), s.title(), Channel.NAVER, null, Set.of(model), plain(r.get(1)),
                                    new SourceRef(r.get(0), r.get(2), date(r.get(3)), r.get(4))));
                boolean naver = s.title().contains("배송·반품");
                if (!naver && !s.title().contains("문의")) continue;
                for (int n = 0; n < s.paragraphs().size(); n++) {
                    String p = s.paragraphs().get(n);
                    policies.add(new PolicyRow(prefix + "-" + i + "-" + (n + 1), s.title(), naver ? Channel.NAVER : Channel.MAKER, null,
                            Set.of(model), bullet(p), naver ? page : source(p)));
                }
            }
            return policies;
        }

        /** "제조사 고객지원" 한 줄 → 스토어 전체 정책. 판매 채널 안내는 근거가 아니라 조사 메모라 뺀다. */
        void support(Section s) {
            for (String p : s.paragraphs())
                if (p.contains("**제조사 고객지원**"))
                    policies.add(new PolicyRow(prefix + "-SUPPORT", "제조사 고객지원", Channel.MAKER, null, Set.of(), bullet(p), source(p)));
        }

        /** 상품별 배송·반품 운임 행 + 같은 절의 반품 안내 문단(표에 나온 모델에만 적용). */
        int notes;   // 네이버 절이 둘이어도 NOTE 번호가 겹치지 않게

        void naver(Section s) {
            Set<String> models = new LinkedHashSet<>();
            for (List<List<String>> t : s.tables()) {
                List<String> h = t.getFirst();
                if (!h.getFirst().equals("모델")) continue;
                for (List<String> r : t.subList(1, t.size())) {
                    Match m = match(r.getFirst());
                    models.add(m.model());
                    var text = new StringBuilder(plain(r.getFirst()));
                    String sku = null, url = null;
                    for (int c = 1; c < h.size(); c++) {
                        var link = LINK.matcher(r.get(c));
                        if (link.find()) {
                            url = link.group(2);
                            sku = link.group(1);
                        } else text.append(" / ").append(h.get(c)).append(": ").append(plain(r.get(c)));
                    }
                    if (url == null) throw new IllegalArgumentException("상품 링크가 없습니다: " + r);
                    policies.add(new PolicyRow(prefix + "-NAVER-" + sku, s.title(), Channel.NAVER, m.variant(), Set.of(m.model()), text.toString(),
                            new SourceRef(sku, "네이버 상품 화면 · 반품/교환안내", dateIn(s), url)));
                }
            }
            if (models.isEmpty()) return;   // 화면을 확인하지 못한 스토어
            String url = policies.getLast().source().url();
            for (String p : s.paragraphs())
                if (p.matches(".*(택배사|단순 변심|반품안심).*") && !p.startsWith("확인일") && !p.contains("검색"))
                    policies.add(new PolicyRow(prefix + "-NAVER-NOTE-" + ++notes, "반품·교환", Channel.NAVER, null, models, bullet(p),
                            new SourceRef(null, "네이버 상품 화면 · 반품/교환안내", dateIn(s), url)));
        }

        /** code · 모델 · 적용 범위 · 상담 근거 · 출처. 열 제목의 뜻이 남도록 모델과 적용 범위를 본문 앞에 붙인다. */
        void detail(Section s) {
            for (List<List<String>> t : s.tables()) {
                if (!t.getFirst().equals(List.of("code", "모델", "적용 범위", "상담 근거", "출처"))) continue;
                Set<String> all = new LinkedHashSet<>();
                for (List<String> r : t.subList(1, t.size())) if (!r.get(1).equals(BOTH)) all.add(match(r.get(1)).model());
                for (List<String> r : t.subList(1, t.size())) {
                    boolean both = r.get(1).equals(BOTH);
                    if (both && all.size() != 2) throw new IllegalArgumentException("'두 모델'이 어느 모델인지 알 수 없습니다: " + r.getFirst());
                    Match m = both ? null : match(r.get(1));
                    // ponytail: 출처가 여럿이면 첫 번째만 연결한다. 모두 보여 줘야 하면 POLICY_SOURCE 연결표로
                    String ref = r.get(4).split("\\s*,\\s*")[0];
                    SourceRef src = byRef.get(ref);
                    if (src == null) throw new IllegalArgumentException("없는 출처입니다: " + r.getFirst() + " → " + ref);
                    policies.add(new PolicyRow(r.get(0), r.get(2), channel(r.get(2)), both ? null : m.variant(), both ? all : Set.of(m.model()),
                            (both ? String.join(", ", all) : r.get(1)) + " / " + r.get(2) + ": " + plain(r.get(3)), src));
                }
            }
        }

        /** 그 밖의 절(제조사 보증 등)은 문단마다 한 조각. 제목에 모델이 있으면 그 모델에만. */
        void prose(Section s, int index) {
            // ponytail: 모델명의 첫 단어(브랜드)를 뺀 나머지가 제목에 있으면 그 모델로 본다. 대상 열이 생기면 교체
            Set<String> models = new LinkedHashSet<>();
            for (ProductRow p : products)
                if (p.model().contains(" ") && s.title().contains(p.model().substring(p.model().indexOf(' ') + 1))) models.add(p.model());
            for (int n = 0; n < s.paragraphs().size(); n++) {
                String p = s.paragraphs().get(n);
                policies.add(new PolicyRow(prefix + "-" + index + "-" + (n + 1), s.title(),
                        s.title().matches(".*(공식몰|공식 웹사이트).*") ? Channel.OFFICIAL_MALL : Channel.MAKER, null, models, bullet(p), source(p)));
            }
        }

        record Match(String model, String variant) {}

        /** 정확히 같은 모델, 없으면 "모델 + 에디션" 꼴(가장 긴 모델 우선). */
        Match match(String cell) {
            String v = plain(cell);
            String best = null;
            for (ProductRow p : products) {
                if (p.model().equals(v)) return new Match(v, null);
                if (v.startsWith(p.model() + " ") && (best == null || p.model().length() > best.length())) best = p.model();
            }
            if (best == null) throw new IllegalArgumentException("없는 모델입니다: " + v);
            return new Match(best, v.substring(best.length() + 1));
        }

        SourceRef source(String paragraph) {
            var m = LINK.matcher(paragraph);
            SourceRef last = null;
            while (m.find()) {
                SourceRef known = byUrl.get(m.group(2));
                var d = CHECKED.matcher(paragraph);   // 글의 게시일이 아니라 우리가 확인한 날
                LocalDate on = d.find() ? LocalDate.parse(d.group(1)) : fileDate.orElseThrow(() -> new IllegalArgumentException("확인일이 없습니다"));
                last = known != null ? known : new SourceRef(null, m.group(1), on, m.group(2));
            }
            if (last == null) throw new IllegalArgumentException("출처 링크가 없습니다: " + paragraph);
            return last;
        }

        LocalDate dateIn(Section s) {
            for (String p : s.paragraphs()) {
                var d = DATE.matcher(p);
                if (d.find()) return LocalDate.parse(d.group());
            }
            return fileDate.orElseThrow(() -> new IllegalArgumentException("확인일이 없습니다"));
        }
    }

    // ---- 공용 ----

    private static Channel channel(String scope) {
        if (scope.matches(".*몰 주문.*")) return Channel.OFFICIAL_MALL;
        return scope.contains("제조사") ? Channel.MAKER : Channel.ANY;
    }

    private static LocalDate date(String s) {
        var m = DATE.matcher(s);
        if (!m.find()) throw new IllegalArgumentException("확인일이 없습니다: " + s);
        return LocalDate.parse(m.group());
    }

    // 출처 목록이거나, 문서 스스로 "인용 전 상세 대조"라고 적어 둔 절이다. 정책으로 넣지 않는다.
    static final Set<String> UNVERIFIED = Set.of("확인한 출처", "네이버 통합 쇼핑 추가 확인", "반품·교환 조건 확인 대기");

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

    private static String bullet(String s) {
        return plain(s.replaceFirst("^-\\s+", ""));
    }

    /** [글](주소) → 글, 강조 기호 제거. */
    static String plain(String s) {
        return s.replaceAll("\\[([^]]+)]\\([^)]*\\)", "$1").replace("**", "").replace("`", "").strip();
    }
}
