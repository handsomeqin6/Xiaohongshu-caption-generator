package com.example.xiaohongshu.dto;

import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class GenerationForm {

    @NotBlank(message = "主题不能为空")
    @Size(max = 100, message = "主题不能超过 100 个字符")
    private String topic;

    @NotNull(message = "请选择内容类型")
    private ContentType contentType = ContentType.TITLE_AND_BODY;

    @NotNull(message = "请选择内容风格")
    private ContentStyle contentStyle = ContentStyle.REAL_EXPERIENCE;

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic == null ? null : topic.trim();
    }

    public ContentType getContentType() {
        return contentType;
    }

    public void setContentType(ContentType contentType) {
        this.contentType = contentType;
    }

    public ContentStyle getContentStyle() {
        return contentStyle;
    }

    public void setContentStyle(ContentStyle contentStyle) {
        this.contentStyle = contentStyle;
    }
}
