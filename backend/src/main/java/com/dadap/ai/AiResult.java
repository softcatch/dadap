package com.dadap.ai;

import com.dadap.common.Category;
import java.util.List;

public record AiResult(Category category, double confidence, String draft,
                       List<Citation> citations, String model, long latencyMs) {}
