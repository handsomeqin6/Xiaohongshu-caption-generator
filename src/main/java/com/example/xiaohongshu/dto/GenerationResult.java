package com.example.xiaohongshu.dto;

import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

public record GenerationResult(
        String topic,
        ContentType contentType,
        ContentStyle contentStyle,
        String content,
        boolean fallback,
        String message
) {

    public boolean hasTitleSection() {
        return !titleLines().isEmpty();
    }

    public boolean hasBodySection() {
        return StringUtils.hasText(bodyContent());
    }

    public int titleCount() {
        return titleLines().size();
    }

    public int bodyCharacterCount() {
        return bodyContent().replaceAll("\\s+", "").length();
    }

    public int bodyParagraphCount() {
        String body = bodyContent();
        if (!StringUtils.hasText(body)) {
            return 0;
        }
        return (int) body.lines()
                .map(String::trim)
                .filter(StringUtils::hasText)
                .count();
    }

    public String copyContent() {
        return content == null ? "" : content.trim();
    }

    public List<String> titleLines() {
        if (!StringUtils.hasText(content) || contentType == ContentType.BODY) {
            return List.of();
        }

        if (contentType == ContentType.TITLE) {
            return splitTitleLines(content);
        }

        return parseCombinedSections().titles();
    }

    public String bodyContent() {
        if (!StringUtils.hasText(content) || contentType == ContentType.TITLE) {
            return "";
        }

        if (contentType == ContentType.BODY) {
            return content.trim();
        }

        return parseCombinedSections().body();
    }

    private CombinedSections parseCombinedSections() {
        String normalized = content == null ? "" : content.replace("\r\n", "\n").trim();
        int titleIndex = normalized.indexOf("标题：");
        int bodyIndex = normalized.indexOf("正文：");

        if (titleIndex >= 0 && bodyIndex > titleIndex) {
            String titleBlock = normalized.substring(titleIndex + 3, bodyIndex).trim();
            String bodyBlock = normalized.substring(bodyIndex + 3).trim();
            return new CombinedSections(splitTitleLines(titleBlock), bodyBlock);
        }

        List<String> titles = new ArrayList<>();
        List<String> bodyLines = new ArrayList<>();
        for (String rawLine : normalized.split("\n")) {
            String line = rawLine.trim();
            if (!StringUtils.hasText(line)) {
                continue;
            }

            if (titles.size() < 6 && looksLikeTitle(line)) {
                titles.add(stripTitlePrefix(line));
                continue;
            }
            bodyLines.add(rawLine.trim());
        }
        return new CombinedSections(titles, String.join("\n\n", bodyLines).trim());
    }

    private List<String> splitTitleLines(String source) {
        List<String> titles = new ArrayList<>();
        for (String rawLine : source.replace("\r\n", "\n").split("\n")) {
            String line = stripTitlePrefix(rawLine);
            if (looksLikeTitle(line)) {
                titles.add(line);
            }
        }
        return titles;
    }

    private String stripTitlePrefix(String rawLine) {
        return rawLine.trim()
                .replaceFirst("^标题\\s*[:：]\\s*", "")
                .replaceFirst("^\\d+[.)、]\\s*", "")
                .replaceFirst("^[\\-*•]\\s*", "")
                .trim();
    }

    private boolean looksLikeTitle(String line) {
        return StringUtils.hasText(line) && line.length() >= 8;
    }

    private record CombinedSections(List<String> titles, String body) {
    }
}
