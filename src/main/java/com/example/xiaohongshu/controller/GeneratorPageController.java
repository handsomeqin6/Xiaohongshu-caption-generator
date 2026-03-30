package com.example.xiaohongshu.controller;

import com.example.xiaohongshu.domain.ContentStyle;
import com.example.xiaohongshu.domain.ContentType;
import com.example.xiaohongshu.dto.GenerationForm;
import com.example.xiaohongshu.dto.GenerationResult;
import com.example.xiaohongshu.service.ContentGenerationService;
import com.example.xiaohongshu.service.DailyFreeUsageService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class GeneratorPageController {

    private static final String FREE_LIMIT_EXCEEDED_MESSAGE = "今日免费次数已用完";

    private final ContentGenerationService contentGenerationService;
    private final DailyFreeUsageService dailyFreeUsageService;

    public GeneratorPageController(ContentGenerationService contentGenerationService,
                                   DailyFreeUsageService dailyFreeUsageService) {
        this.contentGenerationService = contentGenerationService;
        this.dailyFreeUsageService = dailyFreeUsageService;
    }

    @GetMapping("/")
    public String index(HttpServletRequest request, Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new GenerationForm());
        }
        populateOptions(model, request);
        return "index";
    }

    @PostMapping("/generate")
    public String generate(@Valid @ModelAttribute("form") GenerationForm form,
                           BindingResult bindingResult,
                           HttpServletRequest request,
                           Model model) {
        populateOptions(model, request);
        if (bindingResult.hasErrors()) {
            return "index";
        }

        String clientIp = resolveClientIp(request);
        DailyFreeUsageService.UsageDecision usageDecision =
                dailyFreeUsageService.tryConsume(clientIp);
        applyUsageStatus(model, usageDecision);
        if (!usageDecision.allowed()) {
            model.addAttribute("errorMessage", FREE_LIMIT_EXCEEDED_MESSAGE + "，明天再来试试，或为后续会员能力预留入口。");
            return "index";
        }

        try {
            GenerationResult result = contentGenerationService.generate(form);
            model.addAttribute("result", result);
            if (result.fallback() && result.message() != null) {
                model.addAttribute("warningMessage", result.message());
            }
        } catch (Exception ex) {
            model.addAttribute("errorMessage", "生成暂时失败了，请稍后重试。你也可以换个主题再试试看。");
        }
        return "index";
    }

    private void populateOptions(Model model, HttpServletRequest request) {
        model.addAttribute("contentTypes", ContentType.values());
        model.addAttribute("contentStyles", ContentStyle.values());
        applyUsageStatus(model, dailyFreeUsageService.inspect(resolveClientIp(request)));
    }

    private void applyUsageStatus(Model model, DailyFreeUsageService.UsageDecision usageDecision) {
        model.addAttribute("remainingCount", usageDecision.remaining());
        model.addAttribute("dailyLimit", usageDecision.dailyLimit());
        model.addAttribute("usageAllowed", usageDecision.allowed());
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }

        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }

        return request.getRemoteAddr();
    }
}
