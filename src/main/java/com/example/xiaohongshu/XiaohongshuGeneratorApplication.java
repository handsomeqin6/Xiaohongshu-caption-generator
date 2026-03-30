package com.example.xiaohongshu;

import com.example.xiaohongshu.config.AiProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AiProperties.class)
public class XiaohongshuGeneratorApplication {

    public static void main(String[] args) {
        SpringApplication.run(XiaohongshuGeneratorApplication.class, args);
    }
}
