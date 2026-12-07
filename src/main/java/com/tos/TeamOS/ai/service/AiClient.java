package com.tos.TeamOS.ai.service;

import java.util.Optional;

public interface AiClient {

    boolean isLiveEnabled();

    <T> Optional<T> generateStructuredJson(String systemInstruction, String prompt, Class<T> responseType);
}
