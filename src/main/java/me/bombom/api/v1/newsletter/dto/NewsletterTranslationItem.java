package me.bombom.api.v1.newsletter.dto;

import me.bombom.api.v1.common.validation.LocalizedItem;
import me.bombom.api.v1.common.validation.TranslationLanguage;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import me.bombom.api.v1.newsletter.domain.NewsletterTranslation;

public record NewsletterTranslationItem(
        @TranslationLanguage String language,
        @Size(max = 255) @Pattern(regexp = "(?s).*\\S.*") String name,
        @Size(max = 255) @Pattern(regexp = "(?s).*\\S.*") String description
) implements LocalizedItem {
    public static NewsletterTranslationItem from(NewsletterTranslation row) {
        return new NewsletterTranslationItem(row.getLanguage(), row.getName(), row.getDescription());
    }
}
