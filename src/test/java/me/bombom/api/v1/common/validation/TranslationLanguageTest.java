package me.bombom.api.v1.common.validation;

import jakarta.validation.Validation;
import me.bombom.api.v1.newsletter.dto.NewsletterTranslationItem;
import me.bombom.api.v1.notice.dto.NoticeTranslationItem;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class TranslationLanguageTest {

    @ParameterizedTest
    @CsvSource({"en,true", "ja,false", "fr,false", "zz,false", "ko,false", "EN,false", "eng,false", "en-US,false"})
    void validatesTranslationLanguage(String language, boolean valid) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(new NewsletterTranslationItem(language, "name", null)).isEmpty()).isEqualTo(valid);
            assertThat(validator.validate(new NoticeTranslationItem(language, "title", null)).isEmpty()).isEqualTo(valid);
        }
    }
}
