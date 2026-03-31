package com.example.xiaohongshu.client;

import com.example.xiaohongshu.config.AiProperties;
import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LlmApiClientTests {

    @Test
    void shouldFallbackToTitlesForTitleModeWhenApiKeyMissing() {
        LlmApiClient llmApiClient = new LlmApiClient(new AiProperties());

        LlmApiClient.LlmGenerationResponse response = llmApiClient.generate(
                "学生党减脂早餐",
                ContentType.TITLE,
                ContentStyle.REAL_EXPERIENCE,
                "prompt"
        );

        assertThat(response.fallback()).isTrue();
        assertThat(response.message()).contains("备用内容");
        assertThat(response.content()).contains("学生党减脂早餐");
        assertThat(response.content()).doesNotContain("正文：");
        assertThat(response.content()).doesNotContain("备用风格提示");
        assertThat(response.content().lines())
                .hasSize(10)
                .allMatch(line -> !line.contains("：") && !line.startsWith("标题"));
    }

    @Test
    void shouldNormalizeCombinedResponseReturnedByModel() {
        AiProperties aiProperties = buildConfiguredProperties();
        RestClient.Builder builder = RestClient.builder().baseUrl(aiProperties.getBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(aiProperties.getBaseUrl() + "/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "choices": [
                            {
                              "message": {
                                "content": "```markdown\\n以下是为你生成的内容\\n1. 我试了 7 天才发现敏感肌夏季护肤没必要叠很多层\\n2. 关于敏感肌夏季护肤，我后来最想提醒的是先稳住屏障\\n3. 本来只是想试试，结果敏感肌夏季护肤顺下来后状态稳定很多\\n4. 敏感肌夏季护肤别急着堆功效，这几个细节更关键\\n5. 说实话，敏感肌夏季护肤最怕的不是不护肤而是乱护肤\\n6. 如果你最近也在研究敏感肌夏季护肤，这几个坑先避开\\n最近天气一热，我对敏感肌夏季护肤这件事感受特别深。以前我总觉得只要补水做够就行，后来才发现真正影响状态的，往往是步骤太多、节奏太乱。\\n我现在会先把清洁和保湿稳住，再考虑别的动作。这样做看起来很基础，但皮肤反而没那么容易忽冷忽热，泛红也会少很多。\\n```"
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        LlmApiClient llmApiClient = new LlmApiClient(aiProperties, builder.build());

        LlmApiClient.LlmGenerationResponse response = llmApiClient.generate(
                "敏感肌夏季护肤",
                ContentType.TITLE_AND_BODY,
                ContentStyle.REAL_EXPERIENCE,
                "prompt"
        );

        assertThat(response.fallback()).isFalse();
        assertThat(response.content()).contains("标题：");
        assertThat(response.content()).contains("正文：");
        assertThat(response.content()).doesNotContain("以下是为你生成的内容");
        server.verify();
    }

    @Test
    void shouldFallbackWhenModelResponseIsTooShort() {
        AiProperties aiProperties = buildConfiguredProperties();
        RestClient.Builder builder = RestClient.builder().baseUrl(aiProperties.getBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(aiProperties.getBaseUrl() + "/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "choices": [
                            {
                              "message": {
                                "content": "好的"
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        LlmApiClient llmApiClient = new LlmApiClient(aiProperties, builder.build());

        LlmApiClient.LlmGenerationResponse response = llmApiClient.generate(
                "职场通勤穿搭",
                ContentType.BODY,
                ContentStyle.PRACTICAL,
                "prompt"
        );

        assertThat(response.fallback()).isTrue();
        assertThat(response.message()).contains("备用结果");
        assertThat(response.content()).contains("职场通勤穿搭");
        server.verify();
    }

    @Test
    void shouldFallbackWithTimeoutMessageWhenRequestTimesOut() {
        AiProperties aiProperties = buildConfiguredProperties();
        RestClient restClient = RestClient.builder()
                .baseUrl(aiProperties.getBaseUrl())
                .requestFactory(new TimeoutRequestFactory())
                .build();
        LlmApiClient llmApiClient = new LlmApiClient(aiProperties, restClient);

        LlmApiClient.LlmGenerationResponse response = llmApiClient.generate(
                "租房收纳",
                ContentType.TITLE_AND_BODY,
                ContentStyle.CASUAL,
                "prompt"
        );

        assertThat(response.fallback()).isTrue();
        assertThat(response.message()).contains("超时");
        assertThat(response.content()).contains("标题：");
        assertThat(response.content()).contains("正文：");
    }

    @Test
    void shouldSupplementIncompleteTitlesReturnedByModel() {
        AiProperties aiProperties = buildConfiguredProperties();
        RestClient.Builder builder = RestClient.builder().baseUrl(aiProperties.getBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(aiProperties.getBaseUrl() + "/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "choices": [
                            {
                              "message": {
                                "content": "1. 我试了 7 天才发现通勤穿搭真没我想的复杂\\n2. 早八通勤穿搭顺下来后真的能省很多时间\\n3. 说实话，通勤穿搭最怕的不是不会搭而是乱买"
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        LlmApiClient llmApiClient = new LlmApiClient(aiProperties, builder.build());

        LlmApiClient.LlmGenerationResponse response = llmApiClient.generate(
                "通勤穿搭",
                ContentType.TITLE,
                ContentStyle.PRACTICAL,
                "prompt"
        );

        assertThat(response.fallback()).isTrue();
        assertThat(response.message()).contains("补齐");
        assertThat(response.content().lines()).hasSize(10);
        assertThat(response.content()).contains("早八通勤穿搭顺下来后真的能省很多时间");
        server.verify();
    }

    @Test
    void shouldSupplementCombinedResponseWhenOnlyBodyIsReturned() {
        AiProperties aiProperties = buildConfiguredProperties();
        RestClient.Builder builder = RestClient.builder().baseUrl(aiProperties.getBaseUrl());
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(aiProperties.getBaseUrl() + "/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {
                          "choices": [
                            {
                              "message": {
                                "content": "最近我一直在琢磨敏感肌夏季护肤这件事，因为天气一热之后皮肤状态会反复。\\n\\n我后来发现，真正影响状态的不是叠很多步骤，而是先把清洁和保湿顺序稳住。这样做看起来很基础，但泛红和紧绷感会少很多。\\n\\n现在我会先把最容易刺激的地方减下来，再慢慢看有没有必要加别的动作。"
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        LlmApiClient llmApiClient = new LlmApiClient(aiProperties, builder.build());

        LlmApiClient.LlmGenerationResponse response = llmApiClient.generate(
                "敏感肌夏季护肤",
                ContentType.TITLE_AND_BODY,
                ContentStyle.REAL_EXPERIENCE,
                "prompt"
        );

        assertThat(response.fallback()).isTrue();
        assertThat(response.message()).contains("补齐");
        assertThat(response.content()).contains("标题：");
        assertThat(response.content()).contains("正文：");
        assertThat(response.content()).contains("真正影响状态的不是叠很多步骤");
        server.verify();
    }

    private AiProperties buildConfiguredProperties() {
        AiProperties aiProperties = new AiProperties();
        aiProperties.setApiKey("test-key");
        aiProperties.setBaseUrl("https://example.test");
        return aiProperties;
    }

    private static final class TimeoutRequestFactory implements ClientHttpRequestFactory {

        @Override
        public ClientHttpRequest createRequest(URI uri, HttpMethod httpMethod) throws IOException {
            throw new ResourceAccessException("Read timed out");
        }
    }
}
