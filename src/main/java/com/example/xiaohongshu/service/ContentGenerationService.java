package com.example.xiaohongshu.service;

import com.example.xiaohongshu.dto.GenerationResult;
import com.example.xiaohongshu.dto.GenerationForm;

public interface ContentGenerationService {

    GenerationResult generate(GenerationForm form);
}
