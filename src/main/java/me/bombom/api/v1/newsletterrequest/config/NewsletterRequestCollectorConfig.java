package me.bombom.api.v1.newsletterrequest.config;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnExpression("${newsletter-request.collector.enabled:false} and '${newsletter-request.collector.provider:gemini}' == 'claude'")
public class NewsletterRequestCollectorConfig {

    @Bean
    public AnthropicClient newsletterRequestAnthropicClient(NewsletterRequestCollectProperties properties) {
        return AnthropicOkHttpClient.builder()
                .apiKey(properties.getLlmApiKey())
                .build();
    }
}
