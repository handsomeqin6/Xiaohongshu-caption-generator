package com.example.xiaohongshu.controller;

import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import com.example.xiaohongshu.dto.GenerationForm;
import com.example.xiaohongshu.dto.GenerationResult;
import com.example.xiaohongshu.service.ContentGenerationService;
import com.example.xiaohongshu.service.DailyFreeUsageService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class GeneratorPageControllerTests {

    @Test
    void shouldRejectBlankTopicBeforeConsumingQuota() throws Exception {
        AtomicInteger invocationCount = new AtomicInteger();
        TrackingDailyFreeUsageService usageService = new TrackingDailyFreeUsageService();
        MockMvc mockMvc = buildMockMvc(form -> {
            invocationCount.incrementAndGet();
            return new GenerationResult("x", ContentType.TITLE, ContentStyle.PRACTICAL, "x", false, null);
        }, usageService);

        mockMvc.perform(post("/generate")
                        .param("topic", " ")
                        .param("contentType", ContentType.TITLE.name())
                        .param("contentStyle", ContentStyle.PRACTICAL.name()))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(model().attributeHasFieldErrors("form", "topic"));

        assertThat(invocationCount.get()).isZero();
        assertThat(usageService.tryConsumeCalls()).isZero();
    }

    @Test
    void shouldRenderFriendlyErrorWhenGenerationFails() throws Exception {
        MockMvc mockMvc = buildMockMvc(form -> {
            throw new RuntimeException("boom");
        }, new TrackingDailyFreeUsageService());

        mockMvc.perform(post("/generate")
                        .param("topic", "职场通勤穿搭")
                        .param("contentType", ContentType.TITLE_AND_BODY.name())
                        .param("contentStyle", ContentStyle.REAL_EXPERIENCE.name()))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(model().attribute("errorMessage", "生成暂时失败了，请稍后重试。你也可以换个主题再试试看。"));
    }

    @Test
    void shouldExposeWarningWhenFallbackContentIsReturned() throws Exception {
        MockMvc mockMvc = buildMockMvc(form -> new GenerationResult(
                "职场通勤穿搭",
                ContentType.TITLE,
                ContentStyle.PRACTICAL,
                "备用标题",
                true,
                "AI 服务暂时不稳定"
        ), new TrackingDailyFreeUsageService());

        mockMvc.perform(post("/generate")
                        .param("topic", "职场通勤穿搭")
                        .param("contentType", ContentType.TITLE.name())
                        .param("contentStyle", ContentStyle.PRACTICAL.name()))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(model().attributeExists("result"))
                .andExpect(model().attribute("warningMessage", "AI 服务暂时不稳定"));
    }

    private MockMvc buildMockMvc(ContentGenerationService contentGenerationService,
                                 DailyFreeUsageService dailyFreeUsageService) {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        return MockMvcBuilders
                .standaloneSetup(new GeneratorPageController(contentGenerationService, dailyFreeUsageService))
                .setValidator(validator)
                .build();
    }

    private static final class TrackingDailyFreeUsageService extends DailyFreeUsageService {

        private final AtomicInteger tryConsumeCalls = new AtomicInteger();

        private TrackingDailyFreeUsageService() {
            super(Clock.fixed(Instant.parse("2026-03-30T10:00:00Z"), ZoneId.of("Asia/Shanghai")));
        }

        @Override
        public UsageDecision tryConsume(String ip) {
            tryConsumeCalls.incrementAndGet();
            return super.tryConsume(ip);
        }

        private int tryConsumeCalls() {
            return tryConsumeCalls.get();
        }
    }
}
