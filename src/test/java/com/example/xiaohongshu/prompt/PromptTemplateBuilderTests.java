package com.example.xiaohongshu.prompt;

import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PromptTemplateBuilderTests {

    private final PromptTemplateBuilder promptTemplateBuilder = new PromptTemplateBuilder();

    @Test
    void shouldIncludePracticalStyleGuidanceForTitlePrompt() {
        String prompt = promptTemplateBuilder.buildUserPrompt(
                "  职场通勤   穿搭  ",
                ContentType.TITLE,
                ContentStyle.PRACTICAL
        );

        assertThat(prompt)
                .contains("主题：职场通勤 穿搭")
                .contains("当前风格：干货分享风")
                .contains("10 条适合小红书发布的标题")
                .contains("重点多给可执行结论、方法、经验和避坑点");
    }

    @Test
    void shouldIncludeCasualVoiceHintForBodyPrompt() {
        String prompt = promptTemplateBuilder.buildUserPrompt(
                "学生党减脂早餐",
                ContentType.BODY,
                ContentStyle.CASUAL
        );

        assertThat(prompt)
                .contains("当前风格：口语轻松风")
                .contains("写法像在和朋友聊天")
                .contains("只输出 1 篇完整正文");
    }

    @Test
    void shouldRequireStructuredOutputForCombinedPrompt() {
        String prompt = promptTemplateBuilder.buildUserPrompt(
                "敏感肌夏季护肤",
                ContentType.TITLE_AND_BODY,
                ContentStyle.REAL_EXPERIENCE
        );

        assertThat(prompt)
                .contains("输出格式必须严格遵守")
                .contains("标题：")
                .contains("正文：")
                .contains("当前风格：真实经历风");
    }

    @Test
    void shouldAddAudienceAndGoalForTitlePrompt() {
        String prompt = promptTemplateBuilder.buildUserPrompt(
                "租房收纳",
                ContentType.TITLE,
                ContentStyle.CASUAL
        );

        assertThat(prompt)
                .contains("目标读者：正在小红书寻找经验、避坑、种草或实用建议的中文用户")
                .contains("内容目标：先让人想点开")
                .contains("每行一条");
    }
}
