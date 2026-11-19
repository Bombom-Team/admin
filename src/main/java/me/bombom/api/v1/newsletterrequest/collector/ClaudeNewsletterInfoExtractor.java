package me.bombom.api.v1.newsletterrequest.collector;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import java.util.List;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.newsletterrequest.config.NewsletterRequestCollectProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnExpression("${newsletter-request.collector.enabled:false} and '${newsletter-request.collector.provider:gemini}' == 'claude'")
public class ClaudeNewsletterInfoExtractor implements NewsletterInfoExtractor {

    private static final long MAX_TOKENS = 16_000L;
    private static final String DEFAULT_MODEL = "claude-opus-5-5";

    private final AnthropicClient newsletterRequestAnthropicClient;
    private final NewsletterRequestCollectProperties properties;

    @Override
    public ExtractedNewsletterInfo extract(
            String requestedName,
            FetchedNewsletterPage page,
            List<String> categoryNames
    ) {
        StructuredMessageCreateParams<ExtractedNewsletterInfo> params = MessageCreateParams.builder()
                .model(properties.getModelOrDefault(DEFAULT_MODEL))
                .maxTokens(MAX_TOKENS)
                .system(NewsletterInfoPrompt.SYSTEM)
                .outputConfig(ExtractedNewsletterInfo.class)
                .addUserMessage(NewsletterInfoPrompt.user(requestedName, page, categoryNames))
                .build();
        try {
            return readResult(newsletterRequestAnthropicClient.messages().create(params));
        } catch (AnthropicException exception) {
            throw new CollectFailedException("LLM 호출 실패: " + exception.getMessage(), exception);
        }
    }

    private ExtractedNewsletterInfo readResult(StructuredMessage<ExtractedNewsletterInfo> message) {
        StopReason stopReason = message.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stopReason) || StopReason.MAX_TOKENS.equals(stopReason)) {
            throw new CollectFailedException("LLM 응답 중단: " + stopReason);
        }
        return message.content()
                .stream()
                .flatMap(block -> block.text().stream())
                .map(textBlock -> textBlock.text())
                .findFirst()
                .orElseThrow(() -> new CollectFailedException("LLM 응답에 결과가 없음"));
    }
}
