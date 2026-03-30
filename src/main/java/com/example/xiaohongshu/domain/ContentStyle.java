package com.example.xiaohongshu.domain;

public enum ContentStyle {
    PRACTICAL("干货分享风"),
    REAL_EXPERIENCE("真实经历风"),
    EMOTIONAL_RECOMMENDATION("情绪种草风"),
    CASUAL("口语轻松风");

    private final String label;

    ContentStyle(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
