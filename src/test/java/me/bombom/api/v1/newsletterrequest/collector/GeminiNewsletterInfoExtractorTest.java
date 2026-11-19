package me.bombom.api.v1.newsletterrequest.collector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.bombom.api.v1.newsletterrequest.config.NewsletterRequestCollectProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * Gemini API를 호출하지 않고 WebClient 응답을 대역으로 바꿔 요청 형식과 응답 파싱만 검증한다.
 */
class GeminiNewsletterInfoExtractorTest {

    private static final String API_KEY = "test-api-key";
    private static final List<String> CATEGORY_NAMES = List.of("IT/테크", "경제");
    private static final FetchedNewsletterPage PAGE = new FetchedNewsletterPage(
            "https://weeklydev.stibee.com",
            "주간 개발 노트",
            null,
            null,
            null,
            null,
            "매주 월요일 개발 소식을 보내드려요.",
            List.of()
    );

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<ClientRequest> requests = new ArrayList<>();
    private NewsletterRequestCollectProperties properties;

    @BeforeEach
    void setUp() {
        properties = new NewsletterRequestCollectProperties();
        ReflectionTestUtils.setField(properties, "llmApiKey", API_KEY);
        ReflectionTestUtils.setField(properties, "model", "");
    }

    @Test
    void 응답의_JSON_텍스트를_추출_정보로_변환한다() throws Exception {
        // given
        String extracted = objectMapper.writeValueAsString(Map.of(
                "name", "주간 개발 노트",
                "categoryName", "IT/테크",
                "issueCycle", "매주 월요일",
                "subscribeUrl", "https://weeklydev.stibee.com/subscribe"
        ));
        GeminiNewsletterInfoExtractor extractor = extractorRespondingWith(HttpStatus.OK, geminiResponse(extracted, "STOP"));

        // when
        ExtractedNewsletterInfo info = extractor.extract("주간 개발 노트", PAGE, CATEGORY_NAMES);

        // then
        assertSoftly(softly -> {
            softly.assertThat(info.name()).isEqualTo("주간 개발 노트");
            softly.assertThat(info.categoryNameIn(CATEGORY_NAMES)).isEqualTo("IT/테크");
            softly.assertThat(info.issueCycle()).isEqualTo("매주 월요일");
            softly.assertThat(info.subscribeUrl()).isEqualTo("https://weeklydev.stibee.com/subscribe");
            softly.assertThat(info.sender()).isNull();
        });
    }

    @Test
    void 모델을_설정하지_않으면_기본_모델로_API_키_헤더와_함께_요청한다() throws Exception {
        // given
        GeminiNewsletterInfoExtractor extractor = extractorRespondingWith(HttpStatus.OK, geminiResponse("{}", "STOP"));

        // when
        extractor.extract("주간 개발 노트", PAGE, CATEGORY_NAMES);

        // then
        ClientRequest request = requests.getFirst();
        assertSoftly(softly -> {
            softly.assertThat(request.url().toString())
                    .isEqualTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent");
            softly.assertThat(request.headers().getFirst("x-goog-api-key")).isEqualTo(API_KEY);
        });
    }

    @Test
    void 설정한_모델이_있으면_그_모델로_요청한다() throws Exception {
        // given
        ReflectionTestUtils.setField(properties, "model", "gemini-3.5-flash");
        GeminiNewsletterInfoExtractor extractor = extractorRespondingWith(HttpStatus.OK, geminiResponse("{}", "STOP"));

        // when
        extractor.extract("주간 개발 노트", PAGE, CATEGORY_NAMES);

        // then
        assertThat(requests.getFirst().url().getPath()).endsWith("/gemini-3.5-flash:generateContent");
    }

    @Test
    void 응답이_정상_종료되지_않으면_수집_실패로_처리한다() throws Exception {
        // given
        GeminiNewsletterInfoExtractor extractor = extractorRespondingWith(HttpStatus.OK, geminiResponse("{\"name\":", "MAX_TOKENS"));

        // when & then
        assertThatThrownBy(() -> extractor.extract("주간 개발 노트", PAGE, CATEGORY_NAMES))
                .isInstanceOf(CollectFailedException.class)
                .hasMessageContaining("MAX_TOKENS");
    }

    @Test
    void 응답_텍스트가_JSON이_아니면_수집_실패로_처리한다() throws Exception {
        // given
        GeminiNewsletterInfoExtractor extractor = extractorRespondingWith(HttpStatus.OK, geminiResponse("주간 개발 노트입니다", "STOP"));

        // when & then
        assertThatThrownBy(() -> extractor.extract("주간 개발 노트", PAGE, CATEGORY_NAMES))
                .isInstanceOf(CollectFailedException.class)
                .hasMessageContaining("파싱 실패");
    }

    @Test
    void 재시도할_수_없는_오류는_한_번만_요청하고_실패로_처리한다() {
        // given
        GeminiNewsletterInfoExtractor extractor = extractorRespondingWith(HttpStatus.BAD_REQUEST, "{\"error\":{\"code\":400}}");

        // when & then
        assertThatThrownBy(() -> extractor.extract("주간 개발 노트", PAGE, CATEGORY_NAMES))
                .isInstanceOf(CollectFailedException.class)
                .hasMessageContaining("400");
        assertThat(requests).hasSize(1);
    }

    private GeminiNewsletterInfoExtractor extractorRespondingWith(
            HttpStatus status,
            String body
    ) {
        WebClient.Builder builder = WebClient.builder()
                .exchangeFunction(request -> {
                    requests.add(request);
                    return Mono.just(ClientResponse.create(status)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .body(body)
                            .build());
                });
        return new GeminiNewsletterInfoExtractor(builder, objectMapper, properties);
    }

    private String geminiResponse(
            String text,
            String finishReason
    ) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "candidates", List.of(Map.of(
                        "content", Map.of("parts", List.of(Map.of("text", text))),
                        "finishReason", finishReason
                ))
        ));
    }
}
