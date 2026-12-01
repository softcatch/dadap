package com.dadap.store;

import jakarta.persistence.*;

/** 스토어. code = knowledge/stores/&lt;code&gt;.md */
@Entity
@Table(name = "store")
public class Store {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 50) public String code;
    @Column(nullable = false, length = 100) public String name;
}
