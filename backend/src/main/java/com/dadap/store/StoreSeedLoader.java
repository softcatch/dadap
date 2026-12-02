package com.dadap.store;

import com.dadap.store.StoreDoc.PolicyRow;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 시작할 때 knowledge/stores/*.md를 DB와 맞춘다. 하나라도 잘못되면 전부 되돌리고 이전 내용을 쓴다. */
@Component
@Order(1)
public class StoreSeedLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(StoreSeedLoader.class);

    /** storeCode가 null이면 네이버 공통. */
    record Entry(String storeCode, PolicyRow row) {}

    record Docs(List<StoreDoc> stores, List<Entry> policies) {
        /** 정책 출처 중 그 상품번호의 네이버 상품 화면. 확인한 화면이 없으면 null. */
        String pageOf(String sku) {
            if (sku == null) return null;
            return policies.stream().map(e -> e.row().source().url()).filter(u -> u != null && u.matches("https://[a-z.]*naver\\.com/[^#?]*/products/" + sku + "([#?].*)?"))
                    .map(u -> u.replaceFirst("[#?].*$", "")).findFirst().orElse(null);
        }
    }

    record Result(int added, int changed, int same, int retired) {}

    private final StoreRepository stores;
    private final ProductRepository products;
    private final PolicyRepository policies;
    private final SourceRepository sources;
    private final TransactionTemplate tx;
    private final Path dir;

    public StoreSeedLoader(StoreRepository stores, ProductRepository products, PolicyRepository policies, SourceRepository sources,
                           TransactionTemplate tx, @Value("${dadap.knowledge-seed-dir}") Path dir) {
        this.stores = stores;
        this.products = products;
        this.policies = policies;
        this.sources = sources;
        this.tx = tx;
        this.dir = dir.resolve("stores");
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!Files.isDirectory(dir)) return;
        try {
            load(dir);
        } catch (IOException | RuntimeException e) {
            log.error("스토어 문서 등록을 중단하고 이전 내용을 유지합니다", e);
        }
    }

    Result load(Path from) throws IOException {
        Docs docs = read(from);
        Result r = tx.execute(s -> {
            docs.stores().forEach(d -> syncProducts(d, docs));
            return syncPolicies(docs);
        });
        log.info("스토어 {}곳 · 정책 {}건(추가 {} 변경 {} 그대로 {} 사용 중지 {})", docs.stores().size(), docs.policies().size(),
                r.added(), r.changed(), r.same(), r.retired());
        return r;
    }

    /** 모델 표가 있으면 스토어, README는 네이버 공통, 나머지는 상품 하나의 보충 문서. */
    static Docs read(Path dir) throws IOException {
        Map<String, String> texts = new java.util.TreeMap<>();
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : s.filter(p -> p.toString().endsWith(".md")).toList())
                texts.put(p.getFileName().toString().replaceFirst("\\.md$", ""), Files.readString(p));
        }
        List<StoreDoc> stores = new ArrayList<>();
        List<Entry> entries = new ArrayList<>();
        List<String> supplements = new ArrayList<>();
        for (var e : texts.entrySet()) at(e.getKey(), () -> {
            if (e.getKey().equals("README")) {
                StoreDoc.parseCommon(e.getValue()).forEach(p -> entries.add(new Entry(null, p)));
                return;
            }
            StoreDoc d = StoreDoc.parse(e.getKey(), e.getValue().contains("| 모델명 또는 모델 코드") ? e.getValue() : "# 보충");
            if (d.products().isEmpty()) supplements.add(e.getKey());
            else {
                stores.add(d);
                d.policies().forEach(p -> entries.add(new Entry(d.code(), p)));
            }
        });
        for (String code : supplements) at(code, () -> {
            List<PolicyRow> rows = StoreDoc.parseSupplement(code, texts.get(code), stores);
            String model = rows.getFirst().models().iterator().next();
            String store = stores.stream().filter(d -> d.products().stream().anyMatch(p -> p.model().equals(model)))
                    .findFirst().orElseThrow().code();
            rows.forEach(p -> entries.add(new Entry(store, p)));
        });
        Set<String> codes = new HashSet<>();
        for (Entry e : entries)
            if (!codes.add(e.row().code())) throw new IllegalArgumentException("정책 코드가 겹칩니다: " + e.row().code());
        return new Docs(stores, entries);
    }

    private static void at(String file, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(file + ".md: " + e.getMessage(), e);
        }
    }

    // ponytail: 문서에서 빠진 상품은 지우지 않는다(문의가 참조). 판매 중지 표시가 필요해지면 active 컬럼 추가
    private void syncProducts(StoreDoc d, Docs docs) {
        Store store = stores.findByCode(d.code()).orElseGet(Store::new);
        store.code = d.code();
        store.name = d.name();
        stores.save(store);
        List<Product> existing = products.findByStoreId(store.id);
        for (StoreDoc.ProductRow r : d.products()) {
            Product p = existing.stream().filter(x -> x.model.equals(r.model())).findFirst().orElseGet(Product::new);
            p.store = store;
            p.model = r.model();
            p.kind = r.kind();
            p.askItems = r.askItems();
            p.sku = r.sku();
            p.url = docs.pageOf(r.sku());
            products.save(p);
        }
    }

    private Result syncPolicies(Docs docs) {
        Map<String, Store> storeByCode = stores.findAll().stream().collect(Collectors.toMap(s -> s.code, s -> s));
        Map<Long, Map<String, Product>> productsByStore = products.findAll().stream()
                .collect(Collectors.groupingBy(p -> p.store.id, Collectors.toMap(p -> p.model, p -> p)));
        Map<String, Policy> old = policies.findAll().stream().collect(Collectors.toMap(p -> p.code, p -> p));
        Map<String, Source> known = new HashMap<>();
        for (Source s : sources.findAll()) known.put(key(s.store, s.ref, s.screen, s.checkedOn.toString(), s.url), s);

        int added = 0, changed = 0, same = 0, retired = 0;
        for (Entry e : docs.policies()) {
            PolicyRow r = e.row();
            String hash = hash(e);
            Policy p = old.remove(r.code());
            if (p != null && p.active && p.hash.equals(hash)) {
                same++;
                continue;
            }
            if (p == null) {
                p = new Policy();
                added++;
            } else changed++;
            Store store = e.storeCode() == null ? null : storeByCode.get(e.storeCode());
            p.store = store;
            p.code = r.code();
            p.topic = r.topic();
            p.channel = r.channel();
            p.variant = r.variant();
            p.text = r.text();
            p.hash = hash;
            p.active = true;
            p.appliesAll = r.models().isEmpty();
            p.products = new HashSet<>();
            for (String m : r.models()) p.products.add(productsByStore.get(store.id).get(m));
            var s = r.source();
            p.source = known.computeIfAbsent(key(store, s.ref(), s.screen(), s.checkedOn().toString(), s.url()), k -> {
                Source n = new Source();
                n.store = store;
                n.ref = s.ref();
                n.screen = s.screen();
                n.checkedOn = s.checkedOn();
                n.url = s.url();
                return sources.save(n);
            });
            policies.save(p);
        }
        for (Policy p : old.values()) if (p.active) {   // 과거 답변의 근거라 지우지 않는다
            p.active = false;
            retired++;
        }
        return new Result(added, changed, same, retired);
    }

    private static String key(Store s, String... parts) {
        return (s == null ? "-" : s.code) + "|" + String.join("|", java.util.Arrays.asList(parts));
    }

    private static String hash(Entry e) {
        PolicyRow r = e.row();
        String all = String.join("\u0000", String.valueOf(e.storeCode()), r.code(), r.topic(), r.channel().name(), String.valueOf(r.variant()),
                new TreeSet<>(r.models()).toString(), r.text(), r.source().toString());
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(all.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
