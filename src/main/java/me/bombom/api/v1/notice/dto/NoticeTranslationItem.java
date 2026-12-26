package me.bombom.api.v1.notice.dto;

import me.bombom.api.v1.common.validation.LocalizedItem;
import me.bombom.api.v1.common.validation.TranslationLanguage;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import me.bombom.api.v1.notice.domain.NoticeTranslation;

public record NoticeTranslationItem(
        @TranslationLanguage String language,
        @Size(max = 255) @Pattern(regexp = "(?s).*\\S.*") String title,
        @Pattern(regexp = "(?s).*\\S.*") String content
) implements LocalizedItem {
    public static NoticeTranslationItem from(NoticeTranslation row) {
        return new NoticeTranslationItem(row.getLanguage(), row.getTitle(), row.getContent());
    }
}
