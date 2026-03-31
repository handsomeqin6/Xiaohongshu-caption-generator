package com.example.xiaohongshu.client;

import com.example.xiaohongshu.config.AiProperties;
import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
public class LlmApiClient {

    private static final Logger log = LoggerFactory.getLogger(LlmApiClient.class);
    private static final String DEFAULT_TOPIC = "未命名主题";
    private static final int MIN_TITLE_COUNT = 6;
    private static final int TARGET_TITLE_COUNT = 10;
    private static final int TARGET_COMBINED_TITLE_COUNT = 6;
    private static final int MIN_BODY_LENGTH = 80;

    private final AiProperties aiProperties;
    private final RestClient restClient;

    @Autowired
    public LlmApiClient(AiProperties aiProperties) {
        this(aiProperties, buildRestClient(aiProperties));
    }

    LlmApiClient(AiProperties aiProperties, RestClient restClient) {
        this.aiProperties = aiProperties;
        this.restClient = restClient;
    }

    public LlmGenerationResponse generate(String topic,
                                          ContentType contentType,
                                          ContentStyle contentStyle,
                                          String userPrompt) {
        String normalizedTopic = normalizeTopic(topic);
        ContentType safeContentType = contentType == null ? ContentType.TITLE_AND_BODY : contentType;
        ContentStyle safeContentStyle = contentStyle == null ? ContentStyle.REAL_EXPERIENCE : contentStyle;

        if (!StringUtils.hasText(userPrompt)) {
            log.warn("Prompt is blank, fallback content will be used.");
            return fallbackResponse(
                    normalizedTopic,
                    safeContentType,
                    safeContentStyle,
                    "生成请求不完整，已为你返回一版备用内容。"
            );
        }

        if (!StringUtils.hasText(aiProperties.getApiKey())) {
            log.warn("AI API key is missing, fallback content will be used.");
            return fallbackResponse(
                    normalizedTopic,
                    safeContentType,
                    safeContentStyle,
                    "AI 服务暂未完成配置，先给你一版可直接使用的备用内容。"
            );
        }

        ChatCompletionRequest request = new ChatCompletionRequest(
                aiProperties.getModel(),
                List.of(
                        new ChatMessage("system", aiProperties.getSystemPrompt()),
                        new ChatMessage("user", userPrompt)
                ),
                aiProperties.getTemperature()
        );

        try {
            ChatCompletionResponse response = restClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + aiProperties.getApiKey())
                    .body(request)
                    .retrieve()
                    .body(ChatCompletionResponse.class);

            String normalizedContent = normalizeGeneratedContent(safeContentType, extractContent(response));
            ContentRepairResult repairedContent = repairContent(
                    normalizedTopic,
                    safeContentType,
                    safeContentStyle,
                    normalizedContent
            );

            if (repairedContent.usable()) {
                return new LlmGenerationResponse(
                        repairedContent.content(),
                        repairedContent.usedFallback(),
                        repairedContent.message()
                );
            }

            if (!isResponseUsable(normalizedContent, safeContentType)) {
                log.warn("LLM response is blank or unusable for topic [{}], fallback content will be used.", normalizedTopic);
                return fallbackResponse(
                        normalizedTopic,
                        safeContentType,
                        safeContentStyle,
                        "AI 这次返回的内容不够稳定，先给你一版备用结果，稍后可以再生成一次。"
                );
            }

            return new LlmGenerationResponse(normalizedContent, false, null);
        } catch (ResourceAccessException ex) {
            log.warn("LLM network timeout or connection issue for topic [{}], fallback content will be used.", normalizedTopic, ex);
            return fallbackResponse(normalizedTopic, safeContentType, safeContentStyle, buildResourceAccessMessage(ex));
        } catch (RestClientResponseException ex) {
            log.warn("LLM request failed with status {} for topic [{}], fallback content will be used.",
                    ex.getStatusCode(), normalizedTopic, ex);
            return fallbackResponse(normalizedTopic, safeContentType, safeContentStyle, buildHttpErrorMessage(ex));
        } catch (RestClientException ex) {
            log.warn("LLM request failed for topic [{}], fallback content will be used.", normalizedTopic, ex);
            return fallbackResponse(
                    normalizedTopic,
                    safeContentType,
                    safeContentStyle,
                    "AI 服务暂时不太稳定，先给你一版备用内容，稍后再试即可。"
            );
        } catch (Exception ex) {
            log.error("Unexpected error while calling LLM for topic [{}], fallback content will be used.", normalizedTopic, ex);
            return fallbackResponse(
                    normalizedTopic,
                    safeContentType,
                    safeContentStyle,
                    "生成服务刚刚有点波动，先给你一版备用内容，不影响继续使用。"
            );
        }
    }

    private static RestClient buildRestClient(AiProperties aiProperties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(aiProperties.getConnectTimeout());
        requestFactory.setReadTimeout(aiProperties.getReadTimeout());

        return RestClient.builder()
                .baseUrl(aiProperties.getBaseUrl())
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    String extractContent(ChatCompletionResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            return null;
        }

        Choice choice = response.choices().get(0);
        if (choice == null || choice.message() == null) {
            return null;
        }
        return choice.message().content();
    }

    private String normalizeGeneratedContent(ContentType contentType, String rawContent) {
        if (!StringUtils.hasText(rawContent)) {
            return "";
        }

        String content = rawContent
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .trim();

        content = stripMarkdownFence(content);
        content = stripLeadingMetaLines(content);

        return switch (contentType) {
            case TITLE -> normalizeTitles(content);
            case BODY -> normalizeBody(content);
            case TITLE_AND_BODY -> formatCombinedContent(parseCombinedSections(content).titles(), parseCombinedSections(content).body());
        };
    }

    private String normalizeTitles(String content) {
        return String.join("\n", extractUniqueTitles(content, TARGET_TITLE_COUNT));
    }

    private String normalizeBody(String content) {
        String normalized = content
                .replaceFirst("(?i)^正文\\s*[:：]\\s*", "")
                .trim();
        return collapseExcessBlankLines(normalized);
    }

    private CombinedSections parseCombinedSections(String content) {
        String normalized = collapseExcessBlankLines(content);
        if (!StringUtils.hasText(normalized)) {
            return new CombinedSections(List.of(), "");
        }

        List<String> titles = new ArrayList<>();
        List<String> bodyLines = new ArrayList<>();
        boolean bodyStarted = false;

        if (normalized.contains("标题：") && normalized.contains("正文：")) {
            String[] sections = normalized.split("正文：", 2);
            String titleBlock = sections[0].replaceFirst("^标题：", "").trim();
            String bodyBlock = sections.length > 1 ? sections[1].trim() : "";
            return new CombinedSections(
                    extractUniqueTitles(titleBlock, TARGET_TITLE_COUNT),
                    collapseExcessBlankLines(bodyBlock)
            );
        }

        for (String rawLine : normalized.split("\n")) {
            String line = rawLine.trim();
            if (!StringUtils.hasText(line)) {
                if (bodyStarted && !bodyLines.isEmpty()) {
                    bodyLines.add("");
                }
                continue;
            }

            if (line.matches("^标题\\s*[:：]?$")) {
                continue;
            }
            if (line.matches("^正文\\s*[:：]?$")) {
                bodyStarted = true;
                continue;
            }

            String titleCandidate = normalizeTitleLine(line);
            if (!bodyStarted && titles.size() < TARGET_COMBINED_TITLE_COUNT && looksLikeTitle(titleCandidate)) {
                titles.add(titleCandidate);
                continue;
            }

            bodyStarted = true;
            bodyLines.add(line);
        }

        return new CombinedSections(
                deduplicateTitles(titles, TARGET_TITLE_COUNT),
                collapseExcessBlankLines(String.join("\n", bodyLines))
        );
    }

    private String normalizeTitleLine(String line) {
        if (!StringUtils.hasText(line)) {
            return "";
        }

        String normalized = line.trim()
                .replaceFirst("^[\\-*•]+\\s*", "")
                .replaceFirst("^\\d+[.)、]\\s*", "")
                .replaceFirst("(?i)^标题\\s*[:：]\\s*", "")
                .trim();

        if (normalized.startsWith("“") && normalized.endsWith("”") && normalized.length() > 1) {
            normalized = normalized.substring(1, normalized.length() - 1).trim();
        }
        return normalized;
    }

    private String stripMarkdownFence(String content) {
        String normalized = content.trim();
        if (normalized.startsWith("```")) {
            int firstBreak = normalized.indexOf('\n');
            if (firstBreak >= 0) {
                normalized = normalized.substring(firstBreak + 1);
            } else {
                return "";
            }
        }
        if (normalized.endsWith("```")) {
            normalized = normalized.substring(0, normalized.lastIndexOf("```")).trim();
        }
        return normalized.trim();
    }

    private String stripLeadingMetaLines(String content) {
        List<String> retainedLines = new ArrayList<>();
        boolean skipping = true;
        for (String rawLine : content.split("\n")) {
            String line = rawLine.trim();
            if (skipping && isMetaLeadLine(line)) {
                continue;
            }
            skipping = false;
            retainedLines.add(rawLine);
        }
        return String.join("\n", retainedLines).trim();
    }

    private boolean isMetaLeadLine(String line) {
        if (!StringUtils.hasText(line)) {
            return true;
        }

        return line.startsWith("以下是")
                || line.startsWith("下面是")
                || line.startsWith("这是")
                || line.startsWith("为你")
                || line.startsWith("给你")
                || line.startsWith("当然可以")
                || line.startsWith("好的");
    }

    private String collapseExcessBlankLines(String content) {
        return content.replaceAll("\\n{3,}", "\n\n").trim();
    }

    private ContentRepairResult repairContent(String topic,
                                              ContentType contentType,
                                              ContentStyle contentStyle,
                                              String content) {
        return switch (contentType) {
            case TITLE -> repairTitles(topic, contentStyle, content);
            case BODY -> repairBody(topic, contentStyle, content);
            case TITLE_AND_BODY -> repairCombined(topic, contentStyle, content);
        };
    }

    private ContentRepairResult repairTitles(String topic, ContentStyle contentStyle, String content) {
        List<String> modelTitles = extractUniqueTitles(content, TARGET_TITLE_COUNT);
        if (modelTitles.size() >= MIN_TITLE_COUNT) {
            return new ContentRepairResult(String.join("\n", modelTitles), false, null, true);
        }

        if (modelTitles.isEmpty()) {
            return ContentRepairResult.unusable();
        }

        List<String> supplementedTitles = mergeTitles(
                modelTitles,
                buildFallbackTitles(topic, contentStyle).lines().toList(),
                TARGET_TITLE_COUNT
        );

        if (supplementedTitles.size() >= MIN_TITLE_COUNT) {
            return new ContentRepairResult(
                    String.join("\n", supplementedTitles),
                    true,
                    "AI 返回的标题数量不够，已自动补齐一版更完整的备用标题。",
                    true
            );
        }
        return ContentRepairResult.unusable();
    }

    private ContentRepairResult repairBody(String topic, ContentStyle contentStyle, String content) {
        String normalizedBody = normalizeBody(content);
        if (isResponseUsable(normalizedBody, ContentType.BODY)) {
            return new ContentRepairResult(normalizedBody, false, null, true);
        }

        if (StringUtils.hasText(normalizedBody) && normalizedBody.length() >= 40) {
            String supplementedBody = mergeBody(normalizedBody, buildFallbackBody(topic, contentStyle));
            if (isResponseUsable(supplementedBody, ContentType.BODY)) {
                return new ContentRepairResult(
                        supplementedBody,
                        true,
                        "AI 返回的正文偏短，已自动补齐为更完整的版本。",
                        true
                );
            }
        }
        return ContentRepairResult.unusable();
    }

    private ContentRepairResult repairCombined(String topic, ContentStyle contentStyle, String content) {
        CombinedSections parsed = parseCombinedSections(content);
        boolean titlesUsable = parsed.titles().size() >= TARGET_COMBINED_TITLE_COUNT;
        boolean bodyUsable = isResponseUsable(parsed.body(), ContentType.BODY);

        if (titlesUsable && bodyUsable) {
            return new ContentRepairResult(
                    formatCombinedContent(parsed.titles(), parsed.body()),
                    false,
                    null,
                    true
            );
        }

        if (!parsed.titles().isEmpty() || StringUtils.hasText(parsed.body())) {
            List<String> supplementedTitles = mergeTitles(
                    parsed.titles(),
                    buildFallbackTitles(topic, contentStyle).lines().toList(),
                    TARGET_COMBINED_TITLE_COUNT
            );
            String supplementedBody = bodyUsable
                    ? parsed.body()
                    : mergeBody(parsed.body(), buildFallbackBody(topic, contentStyle));

            if (supplementedTitles.size() >= TARGET_COMBINED_TITLE_COUNT
                    && isResponseUsable(supplementedBody, ContentType.BODY)) {
                return new ContentRepairResult(
                        formatCombinedContent(supplementedTitles, supplementedBody),
                        true,
                        "AI 返回了部分内容，已自动补齐为完整版本。",
                        true
                );
            }
        }

        return ContentRepairResult.unusable();
    }

    private boolean isResponseUsable(String content, ContentType contentType) {
        if (!StringUtils.hasText(content)) {
            return false;
        }

        return switch (contentType) {
            case TITLE -> content.lines()
                    .map(String::trim)
                    .filter(this::looksLikeTitle)
                    .count() >= MIN_TITLE_COUNT;
            case BODY -> content.length() >= MIN_BODY_LENGTH && content.contains("\n");
            case TITLE_AND_BODY -> isCombinedResponseUsable(content);
        };
    }

    private boolean isCombinedResponseUsable(String content) {
        if (!content.contains("标题：") || !content.contains("正文：")) {
            return false;
        }

        String[] sections = content.split("正文：", 2);
        if (sections.length < 2) {
            return false;
        }

        long titleCount = sections[0].lines()
                .map(this::normalizeTitleLine)
                .filter(this::looksLikeTitle)
                .count();
        String body = sections[1].trim();
        return titleCount >= MIN_TITLE_COUNT && body.length() >= MIN_BODY_LENGTH;
    }

    private boolean looksLikeTitle(String line) {
        return StringUtils.hasText(line) && line.length() >= 8;
    }

    private List<String> extractUniqueTitles(String content, int limit) {
        List<String> titles = new ArrayList<>();
        if (!StringUtils.hasText(content)) {
            return titles;
        }

        for (String line : content.split("\n")) {
            String normalizedLine = normalizeTitleLine(line);
            if (looksLikeTitle(normalizedLine)) {
                titles.add(normalizedLine);
            }
        }
        return deduplicateTitles(titles, limit);
    }

    private List<String> mergeTitles(List<String> primaryTitles, List<String> backupTitles, int limit) {
        List<String> merged = new ArrayList<>(primaryTitles);
        merged.addAll(backupTitles);
        return deduplicateTitles(merged, limit);
    }

    private List<String> deduplicateTitles(List<String> titles, int limit) {
        Set<String> uniqueTitles = new LinkedHashSet<>();
        for (String title : titles) {
            String normalized = normalizeTitleLine(title);
            if (looksLikeTitle(normalized)) {
                uniqueTitles.add(normalized);
            }
            if (uniqueTitles.size() == limit) {
                break;
            }
        }
        return new ArrayList<>(uniqueTitles);
    }

    private String mergeBody(String partialBody, String fallbackBody) {
        String normalizedPartial = collapseExcessBlankLines(partialBody == null ? "" : partialBody);
        if (!StringUtils.hasText(normalizedPartial)) {
            return collapseExcessBlankLines(fallbackBody);
        }

        String[] paragraphs = collapseExcessBlankLines(fallbackBody).split("\\n\\n");
        List<String> missingParagraphs = new ArrayList<>();
        for (int i = Math.max(0, paragraphs.length - 2); i < paragraphs.length; i++) {
            String paragraph = paragraphs[i].trim();
            if (StringUtils.hasText(paragraph) && !normalizedPartial.contains(paragraph)) {
                missingParagraphs.add(paragraph);
            }
        }

        if (missingParagraphs.isEmpty()) {
            return normalizedPartial;
        }
        return collapseExcessBlankLines(normalizedPartial + "\n\n" + String.join("\n\n", missingParagraphs));
    }

    private String formatCombinedContent(List<String> titles, String body) {
        List<String> safeTitles = deduplicateTitles(titles, TARGET_COMBINED_TITLE_COUNT);
        String normalizedBody = collapseExcessBlankLines(body == null ? "" : body);
        if (safeTitles.isEmpty() && !StringUtils.hasText(normalizedBody)) {
            return "";
        }

        StringBuilder builder = new StringBuilder("标题：\n");
        for (int i = 0; i < safeTitles.size(); i++) {
            builder.append(i + 1).append(". ").append(safeTitles.get(i)).append('\n');
        }
        if (StringUtils.hasText(normalizedBody)) {
            builder.append('\n').append("正文：\n").append(normalizedBody);
        }
        return builder.toString().trim();
    }

    private String buildResourceAccessMessage(ResourceAccessException ex) {
        if (containsTimeout(ex)) {
            return "AI 生成超时了，先给你一版备用内容，稍后可以重新生成。";
        }
        return "AI 服务连接不太稳定，先给你一版备用内容，稍后再试即可。";
    }

    private boolean containsTimeout(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof HttpTimeoutException || current instanceof java.net.SocketTimeoutException) {
                return true;
            }
            String message = current.getMessage();
            if (message != null && message.toLowerCase().contains("timed out")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private String buildHttpErrorMessage(RestClientResponseException ex) {
        if (ex.getStatusCode().is5xxServerError()) {
            return "AI 服务现在有点忙，先给你一版备用内容，稍后再试会更稳。";
        }
        if (ex.getStatusCode().value() == 429) {
            return "AI 服务当前调用较多，先给你一版备用内容，晚一点再生成会更顺。";
        }
        return "模型调用失败了，先给你一版备用内容，不影响继续使用。";
    }

    LlmGenerationResponse fallbackResponse(String topic,
                                           ContentType contentType,
                                           ContentStyle contentStyle,
                                           String message) {
        return new LlmGenerationResponse(buildFallbackContent(topic, contentType, contentStyle), true, message);
    }

    private String buildFallbackContent(String topic, ContentType contentType, ContentStyle contentStyle) {
        return switch (contentType) {
            case TITLE -> buildFallbackTitles(topic, contentStyle);
            case BODY -> buildFallbackBody(topic, contentStyle);
            case TITLE_AND_BODY -> buildFallbackTitleAndBody(topic, contentStyle);
        };
    }

    private String buildFallbackTitles(String topic, ContentStyle contentStyle) {
        return switch (contentStyle) {
            case PRACTICAL -> String.join("\n",
                    "我试了 7 天，才发现 " + topic + " 真没我想的那么难",
                    "关于 " + topic + "，这 5 个细节做对了真的会省很多事",
                    topic + " 想少走弯路，我最想先提醒的是这几步",
                    "本来只是随手试试，结果 " + topic + " 的变化比我想的更明显",
                    "如果你也在纠结 " + topic + "，先看完这几个踩坑点",
                    topic + " 做对以后，整个过程真的会轻松很多",
                    "我以前总在 " + topic + " 上卡住，后来才知道问题出在细节",
                    "说实话，" + topic + " 这件事不是越用力越有效",
                    topic + " 前后差别太明显了，难怪越来越多人开始重视",
                    "关于 " + topic + "，我现在最想复盘的就是这几点"
            );
            case REAL_EXPERIENCE -> String.join("\n",
                    "这件事我前后折腾了半个月，才把 " + topic + " 慢慢理顺",
                    "说实话，踩过坑之后我才知道 " + topic + " 难点根本不在表面",
                    "我本来没太当回事，结果 " + topic + " 这次真的把我点醒了",
                    topic + " 反复试了几轮后，我终于知道哪里最容易出错",
                    "如果再重来一次，" + topic + " 这几个坑我一定先避开",
                    "关于 " + topic + "，我后来才明白顺下来靠的不是硬扛",
                    topic + " 卡了我很久，后来那个转折点真的很关键",
                    "本来以为是方法不够多，后来才发现 " + topic + " 是方向不对",
                    topic + " 这段经历让我最有感触的，其实是这几个细节",
                    "我试完 " + topic + " 后最大的感受，是很多事真的急不得"
            );
            case EMOTIONAL_RECOMMENDATION -> String.join("\n",
                    "本来只是想试试，结果 " + topic + " 真的有点让我离不开了",
                    "这个关于 " + topic + " 的小变化，最近真的很戳我",
                    "我以为只是普通好用，结果 " + topic + " 越试越有惊喜",
                    topic + " 最打动我的不是效果本身，而是这些细节",
                    "如果你最近也在看 " + topic + "，这几个点真的很值得留意",
                    "说实话，" + topic + " 的变化比我预想中温柔太多了",
                    "我最近反复想分享 " + topic + "，主要是因为这几个瞬间",
                    topic + " 真的不是那种一眼惊艳，但会越看越喜欢",
                    "本来没抱太大期待，结果 " + topic + " 状态居然越来越顺",
                    "关于 " + topic + "，我最想安利的其实是这些很小的体验感"
            );
            case CASUAL -> String.join("\n",
                    "本来只是随便试试，结果 " + topic + " 还真比我想的顺很多",
                    "说真的，" + topic + " 这件事我以前想复杂了",
                    "如果你最近也在折腾 " + topic + "，这几个点可以先看看",
                    topic + " 卡住我的不是难，而是之前方法一直没对上",
                    "我后来越想越觉得，" + topic + " 早点改真的会轻松很多",
                    "关于 " + topic + "，我现在最想提醒的就是别急着猛冲",
                    "本来没觉得有多大差别，结果 " + topic + " 前后体验还挺明显",
                    topic + " 试下来之后，我最服气的是这些细节真的有用",
                    "说白了，" + topic + " 顺不顺，很多时候就差这几步",
                    "如果再来一次，" + topic + " 我肯定不会再按以前那套做"
            );
        };
    }

    private String buildFallbackBody(String topic, ContentStyle contentStyle) {
        return """
                %s

                %s

                %s

                %s

                如果你最近也在关注 %s，这条可以先收藏着。你也可以说说你自己最在意的点，或者试下来最有用的方法，我们一起交流。
                """.formatted(
                buildFallbackOpening(topic, contentStyle),
                buildFallbackMiddle(topic, contentStyle),
                buildFallbackDetail(topic, contentStyle),
                buildFallbackClosing(topic, contentStyle),
                topic
        );
    }

    private String buildFallbackOpening(String topic, ContentStyle contentStyle) {
        return switch (contentStyle) {
            case PRACTICAL -> "前段时间我一直在琢磨 " + topic + "，因为我发现很多时候不是自己不够认真，而是做法里有几个关键细节没抓准。";
            case REAL_EXPERIENCE -> "说实话，我一开始真没觉得 " + topic + " 会卡我这么久，结果自己前前后后试了几轮，才慢慢知道问题到底出在哪。";
            case EMOTIONAL_RECOMMENDATION -> "最近我对 " + topic + " 的感受特别深，因为本来只是抱着试试看的心态，结果真的有几个瞬间挺打动我的。";
            case CASUAL -> "我最近折腾 " + topic + " 这件事还挺频繁的，本来以为随便弄弄就行，后来发现真不是这么回事。";
        };
    }

    private String buildFallbackMiddle(String topic, ContentStyle contentStyle) {
        return switch (contentStyle) {
            case PRACTICAL -> "我后来做的第一个调整，就是不再一口气给自己加太多步骤，而是先把最关键的一步稳定下来。这个变化看起来不大，但整个过程一下子就顺很多，也更容易看到结果。";
            case REAL_EXPERIENCE -> "我最开始总觉得是自己不够努力，后来才意识到，很多问题其实是方向没找对。尤其是在 " + topic + " 上，越是着急看到效果，越容易把节奏弄乱。";
            case EMOTIONAL_RECOMMENDATION -> "真正让我改观的是那些很小的细节。不是特别夸张的大变化，而是状态一点点变顺、体验一点点变舒服，反而更容易让人持续下去。";
            case CASUAL -> "后来我才发现，" + topic + " 真不是靠猛冲就能解决的。先把最容易影响体验的那几个点调顺，后面很多事都会自然简单不少。";
        };
    }

    private String buildFallbackDetail(String topic, ContentStyle contentStyle) {
        return switch (contentStyle) {
            case PRACTICAL -> "第二个很明显的感受，是这件事特别吃场景和顺序。顺序对了，时间和精力都会省下来；顺序不对，就会反复返工。所以我现在会先确认最容易出问题的环节，再决定后面怎么做。";
            case REAL_EXPERIENCE -> "对我来说，真正的转折不是突然找到一个万能答案，而是终于知道哪些地方根本不值得硬扛。把这几个坑避开之后，" + topic + " 整体就没有之前那么拧巴了。";
            case EMOTIONAL_RECOMMENDATION -> "我自己最喜欢的是，它不是那种一下子给你特别强刺激的变化，而是会让你在用的过程中慢慢觉得顺眼、顺手、顺心，这种体验反而更真实。";
            case CASUAL -> "而且我后来特别能理解，为什么有的人会一直觉得 " + topic + " 难，是因为表面看起来差不多，实际上细节差一点，体验就会差很多。";
        };
    }

    private String buildFallbackClosing(String topic, ContentStyle contentStyle) {
        return switch (contentStyle) {
            case PRACTICAL -> "现在回头看，" + topic + " 最重要的不是一次做到多完美，而是找到一个自己能长期坚持、而且真的有效的做法。";
            case REAL_EXPERIENCE -> "所以如果你也在这件事上反复卡住，我真心建议先别急着加动作，先把最影响结果的那个点找出来，后面会顺很多。";
            case EMOTIONAL_RECOMMENDATION -> "也是因为这样，我最近会很想分享 " + topic + "，不是想夸它有多神，而是这种慢慢变顺的感觉真的很难得。";
            case CASUAL -> "反正我现在的感受就是，" + topic + " 一旦顺下来，整个人都会轻松很多，之前那种拧巴感会少不少。";
        };
    }

    private String buildFallbackTitleAndBody(String topic, ContentStyle contentStyle) {
        List<String> titles = buildFallbackTitles(topic, contentStyle).lines().limit(6).toList();
        StringBuilder builder = new StringBuilder("标题：\n");
        for (int i = 0; i < titles.size(); i++) {
            builder.append(i + 1).append(". ").append(titles.get(i)).append('\n');
        }
        builder.append('\n').append("正文：\n").append(buildFallbackBody(topic, contentStyle));
        return builder.toString().trim();
    }

    private String normalizeTopic(String topic) {
        if (!StringUtils.hasText(topic)) {
            return DEFAULT_TOPIC;
        }
        return topic.trim().replaceAll("\\s+", " ");
    }

    public record LlmGenerationResponse(String content, boolean fallback, String message) {
    }

    private record ContentRepairResult(String content, boolean usedFallback, String message, boolean usable) {

        private static ContentRepairResult unusable() {
            return new ContentRepairResult("", false, null, false);
        }
    }

    private record CombinedSections(List<String> titles, String body) {
    }

    public record ChatCompletionRequest(String model, List<ChatMessage> messages, Double temperature) {
    }

    public record ChatMessage(String role, String content) {
    }

    public record ChatCompletionResponse(List<Choice> choices) {
    }

    public record Choice(ChatMessage message) {
    }
}
