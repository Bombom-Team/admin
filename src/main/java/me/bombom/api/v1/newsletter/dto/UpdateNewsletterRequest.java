package me.bombom.api.v1.newsletter.dto;

import me.bombom.api.v1.newsletter.domain.NewsletterPreviousStrategy;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import me.bombom.api.v1.common.validation.ValidCountryCode;
import me.bombom.api.v1.common.validation.UniqueTranslationLanguages;
import jakarta.validation.constraints.NotNull;

public record UpdateNewsletterRequest(

        String name,
        String description,
        String imageUrl,
        String email,
        String category,

        String mainPageUrl,
        String subscribeUrl,
        String issueCycle,
        String sender,
        String previousNewsletterUrl,
        Boolean previousAllowed,
        String subscribeMethod,

        NewsletterPreviousStrategy previousStrategy,
        Integer previousFixedCount,
        Integer previousRecentCount,
        Integer previousExposureRatio,
        @UniqueTranslationLanguages
        @Valid List<@NotNull NewsletterTranslationPatch> translations,
        List<@NotBlank @Email @Size(max = 60) String> verificationEmails,
        @ValidCountryCode
        String publicationCountry
) {
    public UpdateNewsletterRequest {
        if (email != null) {
            email = email.strip();
        }
    }
}
