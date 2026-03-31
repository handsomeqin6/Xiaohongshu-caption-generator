package com.example.xiaohongshu.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {

    private static final String DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1";
    private static final String DEFAULT_MODEL = "qwen-plus";
    private static final double DEFAULT_TEMPERATURE = 0.7;
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration DEFAULT_READ_TIMEOUT = Duration.ofSeconds(20);
    private static final String DEFAULT_SYSTEM_PROMPT = """
            你是一名资深的小红书内容策划与创作者，熟悉中文互联网语境、生活方式内容表达和平台阅读习惯。
            你擅长输出高点击率但不过度标题党的标题，以及自然、可信、像真实博主写出来的正文。
            所有输出都必须是简体中文，直接给出最终可发布内容，不要解释思路，不要输出分析过程，不要添加多余前缀。
            严格遵守用户要求的输出格式；如果用户要求标题和正文分区输出，就不要省略区块标题，也不要额外发挥成别的格式。
            不要使用“作为 AI”“以下是”“供你参考”等提示语。
            """;

    private String baseUrl = DEFAULT_BASE_URL;
    private String apiKey;
    private String model = DEFAULT_MODEL;
    private Double temperature = DEFAULT_TEMPERATURE;
    private Duration connectTimeout = DEFAULT_CONNECT_TIMEOUT;
    private Duration readTimeout = DEFAULT_READ_TIMEOUT;
    private String systemPrompt = DEFAULT_SYSTEM_PROMPT;

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        if (StringUtils.hasText(baseUrl)) {
            this.baseUrl = baseUrl.trim();
        }
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = StringUtils.hasText(apiKey) ? apiKey.trim() : null;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        if (StringUtils.hasText(model)) {
            this.model = model.trim();
        }
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        if (temperature != null && temperature >= 0 && temperature <= 2) {
            this.temperature = temperature;
        }
    }

    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(Duration connectTimeout) {
        if (connectTimeout != null && !connectTimeout.isNegative() && !connectTimeout.isZero()) {
            this.connectTimeout = connectTimeout;
        }
    }

    public Duration getReadTimeout() {
        return readTimeout;
    }

    public void setReadTimeout(Duration readTimeout) {
        if (readTimeout != null && !readTimeout.isNegative() && !readTimeout.isZero()) {
            this.readTimeout = readTimeout;
        }
    }

    public String getSystemPrompt() {
        return systemPrompt;
    }

    public void setSystemPrompt(String systemPrompt) {
        if (StringUtils.hasText(systemPrompt)) {
            this.systemPrompt = systemPrompt.trim();
        }
    }
}
