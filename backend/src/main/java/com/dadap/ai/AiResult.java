package com.dadap.ai;

import java.util.List;

public record AiResult(String draft, List<Citation> citations, String model, long latencyMs) {}
