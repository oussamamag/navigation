package com.navigation.ai;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Which LLM provider and model are active (Spring AI). The provider is chosen by
 * {@code spring.ai.model.chat}, so switching providers is a config change only. There is
 * deliberately no "ask the model directly" method: every AI call goes through a governed service
 * (RAG with sources, summary, classification, report draft, statistics insight), each grounded in
 * real data, protected against prompt injection and recorded in {@code ai_conversations}.
 */
@Slf4j
@Service
public class AiService {

  private final String provider;
  private final String model;

  public AiService(
      @Value("${spring.ai.model.chat:ollama}") String provider,
      @Value("${spring.ai.ollama.chat.options.model:}") String ollamaModel,
      @Value("${spring.ai.openai.chat.options.model:}") String openaiModel,
      @Value("${spring.ai.anthropic.chat.options.model:}") String anthropicModel) {
    this.provider = provider;
    this.model = switch (provider) {
      case "openai" -> openaiModel;
      case "anthropic" -> anthropicModel;
      default -> ollamaModel;
    };
  }

  public String provider() {
    return provider;
  }

  public String model() {
    return model;
  }
}
