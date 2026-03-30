package com.example.xiaohongshu.domain;

public enum ContentType {
    TITLE("标题"),
    BODY("正文"),
    TITLE_AND_BODY("标题+正文");

    private final String label;

    ContentType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
