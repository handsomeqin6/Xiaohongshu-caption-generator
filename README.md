<<<<<<< HEAD
# 小红书标题和文案生成器 MVP

一个基于 Java + Spring Boot + Thymeleaf 的最小可用版本，默认接入阿里云百炼的通义千问模型，支持用户输入主题后生成小红书标题、正文，或标题加正文。

项目已经自带 Maven Wrapper，别人克隆后不需要额外安装 Maven。

## 项目结构

```text
xiaohongshu-generator
├── .gitignore
├── .mvn
│   └── wrapper
│       ├── maven-wrapper.jar
│       └── maven-wrapper.properties
├── mvnw
├── mvnw.cmd
├── pom.xml
├── README.md
└── src
    ├── main
    │   ├── java
    │   │   └── com
    │   │       └── example
    │   │           └── xiaohongshu
    │   │               ├── XiaohongshuGeneratorApplication.java
    │   │               ├── client
    │   │               │   └── LlmApiClient.java
    │   │               ├── config
    │   │               │   └── AiProperties.java
    │   │               ├── controller
    │   │               │   └── GeneratorPageController.java
    │   │               ├── domain
    │   │               │   └── ContentType.java
    │   │               ├── dto
    │   │               │   ├── GenerationForm.java
    │   │               │   └── GenerationResult.java
    │   │               ├── prompt
    │   │               │   └── PromptTemplateBuilder.java
    │   │               └── service
    │   │                   ├── ContentGenerationService.java
    │   │                   └── impl
    │   │                       └── LlmContentGenerationService.java
    │   └── resources
    │       ├── application.yml
    │       └── templates
    │           └── index.html
    └── test
        └── java
            └── com
                └── example
                    └── xiaohongshu
                        └── XiaohongshuGeneratorApplicationTests.java
```

## 功能说明

1. 输入主题
2. 选择内容类型：标题 / 正文 / 标题+正文
3. 提交后调用通义千问接口
4. 页面展示生成结果

## 面向中国用户的接入方案

当前项目默认使用阿里云百炼提供的通义千问 OpenAI 兼容接口，中国内地默认接入点为：

`https://dashscope.aliyuncs.com/compatible-mode/v1`

默认模型为：

`qwen-plus`

这样做的好处是：

1. 模型服务本身就是国内可用的通义千问体系
2. 代码仍然保持 OpenAI 兼容结构，后续切换模型成本低
3. 前期 MVP 可以先快速上线，后期再扩展账号体系、限流、审计和缓存

## 配置通义千问

你可以通过环境变量配置阿里云百炼：

```powershell
$env:DASHSCOPE_BASE_URL="https://dashscope.aliyuncs.com/compatible-mode/v1"
$env:DASHSCOPE_API_KEY="你的百炼API Key"
$env:QWEN_MODEL="qwen-plus"
```

如果你希望保留兼容性，项目也同时兼容：

```powershell
$env:AI_BASE_URL="..."
$env:AI_API_KEY="..."
$env:AI_MODEL="..."
```

但当前推荐优先使用 `DASHSCOPE_*` 和 `QWEN_MODEL`。

## 启动方式

### 前置条件

1. 已安装 JDK 17 或更高版本
2. `JAVA_HOME` 指向对应 JDK
3. 可选：配置 `DASHSCOPE_API_KEY` 以调用真实模型

如果没有配置 API Key，项目也能启动，只是会返回内置的备用文案，适合本地演示和联调页面。

### 先跑测试

```powershell
.\mvnw.cmd test
```

```bash
./mvnw test
```

### Windows 一键启动

先配置环境变量：

```powershell
$env:JAVA_HOME="你的 JDK 17+ 安装目录"
$env:Path="$env:JAVA_HOME\bin;$env:Path"
$env:DASHSCOPE_API_KEY="你的百炼API Key"
```

如果只是先把项目跑起来验证页面，上面最后一行可以先不配。

然后直接启动：

```powershell
.\mvnw.cmd spring-boot:run
```

启动成功后访问：

[http://localhost:8080](http://localhost:8080)

### Windows 先执行测试再启动

```powershell
.\mvnw.cmd -v
.\mvnw.cmd test
.\mvnw.cmd spring-boot:run
```

### macOS / Linux 启动

```bash
chmod +x mvnw
export JAVA_HOME="/path/to/jdk-17-or-newer"
export DASHSCOPE_API_KEY="你的百炼API Key"
./mvnw spring-boot:run
```

## 中国用户上线建议

如果这个产品后续要给真实中国用户稳定使用，除了模型切到通义千问，通常还建议一起做这些事情：

1. 服务端优先部署在阿里云中国内地地域，减少跨境网络波动
2. API Key 只放在服务端，前端页面绝不能直接调用模型接口
3. 增加基础限流、超时、错误兜底和日志审计
4. 如果使用自有域名做公网访问，按你的实际上线形态处理备案和合规要求

## 说明

1. 仓库已经包含 `mvnw`、`mvnw.cmd` 和 `.mvn/wrapper`，不需要额外补 Maven Wrapper
2. 第一次执行 `mvnw` 时，会自动下载 Maven 发行包到本机缓存目录
3. 之后再次运行会直接复用，不需要重复下载
4. 项目仍然需要本机已安装 Java 17 或更高版本
5. 如果你的机器同时装了多个 JDK，请确认 `JAVA_HOME` 指向的是 17+ 版本，而不是旧的 JDK 8

