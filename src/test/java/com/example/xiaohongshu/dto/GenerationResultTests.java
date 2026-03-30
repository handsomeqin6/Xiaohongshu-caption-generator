package com.example.xiaohongshu.dto;

import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GenerationResultTests {

    @Test
    void shouldSplitCombinedContentIntoTitlesAndBody() {
        GenerationResult result = new GenerationResult(
                "职场通勤穿搭",
                ContentType.TITLE_AND_BODY,
                ContentStyle.REAL_EXPERIENCE,
                """
                        标题：
                        1. 我试了 2 周，才把职场通勤穿搭慢慢理顺
                        2. 关于职场通勤穿搭，我后来最想提醒的是别太用力
                        3. 说实话，职场通勤穿搭顺下来后早上轻松很多
                        4. 职场通勤穿搭最容易忽略的，其实是这几个细节
                        5. 如果你也在纠结职场通勤穿搭，可以先从这几步开始
                        6. 我以前总觉得没衣服穿，后来才发现是思路问题

                        正文：
                        我以前每天上班前最崩溃的就是站在衣柜前发呆。

                        后来我慢慢发现，通勤穿搭不是衣服越多越好，而是先把思路理顺。
                        """,
                false,
                null
        );

        assertThat(result.hasTitleSection()).isTrue();
        assertThat(result.titleLines()).hasSize(6);
        assertThat(result.hasBodySection()).isTrue();
        assertThat(result.bodyContent()).contains("我以前每天上班前最崩溃的就是站在衣柜前发呆");
    }

    @Test
    void shouldKeepTitleModeAsTitleOnly() {
        GenerationResult result = new GenerationResult(
                "学生党平价护肤",
                ContentType.TITLE,
                ContentStyle.PRACTICAL,
                """
                        我试了 7 天，才发现学生党平价护肤真不用花太多
                        学生党平价护肤想少花冤枉钱，这几个坑一定先避开
                        """,
                false,
                null
        );

        assertThat(result.hasTitleSection()).isTrue();
        assertThat(result.hasBodySection()).isFalse();
        assertThat(result.titleLines()).hasSize(2);
    }
}
