package me.bombom.api.v1.common.translation;

import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TranslationLanguageController {

    @Operation(summary = "뉴스레터와 공지에서 지원하는 번역 언어 조회")
    @GetMapping("/admin/api/v1/translation-languages")
    public List<SupportedTranslationLanguage> getTranslationLanguages() {
        return SupportedTranslationLanguage.SUPPORTED;
    }
}
