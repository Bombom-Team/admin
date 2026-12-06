package me.bombom.api.v1.newsletterrequest.collector;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.bombom.api.v1.newsletterrequest.config.NewsletterRequestCollectProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnExpression("${newsletter-request.collector.enabled:false} and '${newsletter-request.collector.provider:gemini}' == 'gemini'")
public class GeminiNewsletterInfoExtractor implements NewsletterInfoExtractor {

    private static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    private static final String API_KEY_HEADER = "x-goog-api-key";
    private static final int MAX_ATTEMPT_COUNT = 4;
    private static final Duration RETRY_BASE_DELAY = Duration.ofSeconds(3);
    private static final Duration TIMEOUT = Duration.ofSeconds(90);
    private static final List<String> FIELDS = List.of(
            "name",
            "description",
            "categoryName",
            "issueCycle",
            "sender",
            "mainPageUrl",
            "subscribeUrl",
            "subscribeMethod",
            "previousNewsletterUrl",
            "imageUrl"
    );

    private final WebClient.Builder webClientBuilder;
    private final ObjectMapper objectMapper;
    private final NewsletterRequestCollectProperties properties;

    @Override
    public ExtractedNewsletterInfo extract(
            String requestedName,
            FetchedNewsletterPage page,
            List<String> categoryNames
    ) {
        Map<String, Object> body = requestBody(NewsletterInfoPrompt.user(requestedName, page, categoryNames));
        JsonNode response = requestWithRetry(body);
        return readResult(response);
    }

    private JsonNode requestWithRetry(Map<String, Object> body) {
        String uri = BASE_URL + properties.getModelOrDefault(DEFAULT_MODEL) + ":generateContent";
        for (int attempt = 1; attempt <= MAX_ATTEMPT_COUNT; attempt += 1) {
            try {
                return webClientBuilder.build()
                        .post()
                        .uri(uri)
                        .header(API_KEY_HEADER, properties.getLlmApiKey())
                        .bodyValue(body)
                        .retrieve()
                        .bodyToMono(JsonNode.class)
                        .block(TIMEOUT);
            } catch (WebClientResponseException exception) {
                if (isNotRetryable(exception.getStatusCode()) || attempt == MAX_ATTEMPT_COUNT) {
                    throw new CollectFailedException(
                            "LLM 호출 실패: " + exception.getStatusCode().value() + " " + exception.getResponseBodyAsString(),
                            exception
                    );
                }
                log.info("LLM 호출 재시도: attempt={}, status={}", attempt, exception.getStatusCode().value());
                sleep(RETRY_BASE_DELAY.multipliedBy(attempt));
            } catch (WebClientRequestException exception) {
                throw new CollectFailedException("LLM 요청 실패: " + exception.getMessage(), exception);
            }
        }
        throw new CollectFailedException("LLM 호출 실패: 재시도 초과");
    }

    private ExtractedNewsletterInfo readResult(JsonNode response) {
        JsonNode candidate = response.path("candidates").path(0);
        String finishReason = candidate.path("finishReason").asText();
        String text = candidate.path("content").path("parts").path(0).path("text").asText(null);
        if (text == null || !"STOP".equals(finishReason)) {
            throw new CollectFailedException("LLM 응답 중단: " + finishReason);
        }
        try {
            return objectMapper.readValue(text, ExtractedNewsletterInfo.class);
        } catch (JsonProcessingException exception) {
            throw new CollectFailedException("LLM 응답 파싱 실패: " + exception.getMessage(), exception);
        }
    }

    private static Map<String, Object> requestBody(String userPrompt) {
        Map<String, Object> nullableString = Map.of("type", "STRING", "nullable", true);
        Map<String, Object> fieldSchemas = new LinkedHashMap<>();
        FIELDS.forEach(field -> fieldSchemas.put(field, nullableString));
        return Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", NewsletterInfoPrompt.SYSTEM))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userPrompt)))),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "responseSchema", Map.of("type", "OBJECT", "properties", fieldSchemas, "required", FIELDS),
                        "temperature", 0.2
                )
        );
    }

    private static boolean isNotRetryable(HttpStatusCode statusCode) {
        int value = statusCode.value();
        return value != 429 && value != 500 && value != 503;
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new CollectFailedException("LLM 재시도 대기 중 중단", exception);
        }
    }
}
