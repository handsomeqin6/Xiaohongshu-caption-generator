package com.example.xiaohongshu.service.impl;

import com.example.xiaohongshu.client.LlmApiClient;
import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import com.example.xiaohongshu.dto.GenerationForm;
import com.example.xiaohongshu.dto.GenerationResult;
import com.example.xiaohongshu.prompt.PromptTemplateBuilder;
import com.example.xiaohongshu.service.ContentGenerationService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Objects;

@Service
public class LlmContentGenerationService implements ContentGenerationService {

    private static final String DEFAULT_TOPIC = "未命名主题";

    private final PromptTemplateBuilder promptTemplateBuilder;
    private final LlmApiClient llmApiClient;

    public LlmContentGenerationService(PromptTemplateBuilder promptTemplateBuilder,
                                       LlmApiClient llmApiClient) {
        this.promptTemplateBuilder = promptTemplateBuilder;
        this.llmApiClient = llmApiClient;
    }

    @Override
    public GenerationResult generate(GenerationForm form) {
        Objects.requireNonNull(form, "form must not be null");

        String topic = StringUtils.hasText(form.getTopic()) ? form.getTopic().trim() : DEFAULT_TOPIC;
        ContentType contentType = form.getContentType() == null ? ContentType.TITLE_AND_BODY : form.getContentType();
        ContentStyle contentStyle = form.getContentStyle() == null ? ContentStyle.REAL_EXPERIENCE : form.getContentStyle();

        String prompt = promptTemplateBuilder.buildUserPrompt(topic, contentType, contentStyle);
        LlmApiClient.LlmGenerationResponse response = llmApiClient.generate(topic, contentType, contentStyle, prompt);

        return new GenerationResult(
                topic,
                contentType,
                contentStyle,
                response.content(),
                response.fallback(),
                response.message()
        );
    }
}
