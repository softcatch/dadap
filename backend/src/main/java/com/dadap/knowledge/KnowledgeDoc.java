package com.dadap.knowledge;

import com.dadap.common.Category;
import jakarta.persistence.*;
import java.time.Instant;

/** 계약: docs/overview.md §7. 로직은 에이전트 B. 조각(벡터)은 Spring AI VectorStore에 metadata docId로 저장. */
@Entity
@Table(name = "knowledge_doc")
public class KnowledgeDoc {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, length = 200) public String title;
    @Enumerated(EnumType.STRING) @Column(length = 20) public Category category;
    @Column(length = 500) public String sourceUrl;
    public int chunkCount;
    @Column(nullable = false) public Instant createdAt = Instant.now();
}
