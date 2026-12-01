package com.dadap.knowledge;

import com.dadap.common.Category;
import jakarta.persistence.*;
import java.time.Instant;

/** 조각(벡터)은 Spring AI VectorStore에 metadata docId로 저장. */
@Entity
@Table(name = "knowledge_doc")
public class KnowledgeDoc {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, length = 200) public String title;
    @Enumerated(EnumType.STRING) @Column(length = 20) public Category category;
    @Column(length = 500) public String sourceUrl;
    @Column(length = 20) public String checkedOn;      // 원문 확인일
    @Column(length = 200) public String seedFile;      // 자동 등록한 파일명(직접 올린 문서는 null)
    @Column(length = 64) public String hash;           // 자동 등록한 파일의 해시
    public int chunkCount;
    @Column(nullable = false) public Instant createdAt = Instant.now();
}
