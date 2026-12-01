package com.dadap.store;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 시작할 때 knowledge/stores/*.md를 DB와 맞춘다. 파일 하나라도 잘못되면 전부 되돌리고 이전 내용을 쓴다. */
@Component
public class StoreSeedLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(StoreSeedLoader.class);

    private final StoreRepository stores;
    private final ProductRepository products;
    private final TransactionTemplate tx;
    private final Path dir;

    public StoreSeedLoader(StoreRepository stores, ProductRepository products, TransactionTemplate tx,
                           @Value("${dadap.knowledge-seed-dir}") Path dir) {
        this.stores = stores;
        this.products = products;
        this.tx = tx;
        this.dir = dir.resolve("stores");
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!Files.isDirectory(dir)) return;
        try {
            List<StoreDoc> docs = read(dir);
            tx.executeWithoutResult(s -> docs.forEach(this::sync));
            log.info("스토어 {}곳, 상품 {}개를 맞췄습니다", docs.size(), docs.stream().mapToInt(d -> d.products().size()).sum());
        } catch (IOException | RuntimeException e) {
            log.error("스토어 문서 등록을 중단하고 이전 내용을 유지합니다", e);
        }
    }

    /** 상품 표가 있는 파일만 스토어다(README, 상품 한 개짜리 보충 문서는 제외). */
    static List<StoreDoc> read(Path dir) throws IOException {
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) {
            files = s.filter(p -> p.toString().endsWith(".md")).sorted().toList();
        }
        List<StoreDoc> out = new java.util.ArrayList<>();
        for (Path f : files) {
            String code = f.getFileName().toString().replaceFirst("\\.md$", "");
            try {
                StoreDoc d = StoreDoc.parse(code, Files.readString(f));
                if (!d.products().isEmpty()) out.add(d);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(f.getFileName() + ": " + e.getMessage(), e);
            }
        }
        return out;
    }

    // ponytail: 문서에서 빠진 상품은 지우지 않는다(문의가 참조). 판매 중지 표시가 필요해지면 active 컬럼 추가
    private void sync(StoreDoc d) {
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
            products.save(p);
        }
    }
}
