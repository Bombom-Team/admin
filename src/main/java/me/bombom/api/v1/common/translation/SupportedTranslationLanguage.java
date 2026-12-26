package me.bombom.api.v1.common.translation;

import java.util.List;

public record SupportedTranslationLanguage(String code, String label) {

    // 번역 언어 코드는 ISO 639-1을 따른다.
    public static final List<SupportedTranslationLanguage> SUPPORTED = List.of(
            new SupportedTranslationLanguage("en", "영어")
    );

    public static boolean supports(String code) {
        return SUPPORTED.stream().anyMatch(language -> language.code().equals(code));
    }
}
