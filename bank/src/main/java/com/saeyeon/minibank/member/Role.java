package com.saeyeon.minibank.member;

public enum Role {
    CUSTOMER("고객"), COUNSELOR("상담원"), ADMIN("관리자");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() { return label; }
}
