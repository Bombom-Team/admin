package me.bombom.api.v1.newsletter.dto;

import com.querydsl.core.annotations.QueryProjection;
import java.time.LocalDate;

public record GetNewsletterResponse(
        Long id,
        String name,
        String description,
        String imageUrl,
        String email,
        String categoryName,

        // Detail fields
        String mainPageUrl,
        String subscribeUrl,
        String issueCycle,
        int subscriptionCount,
        String sender,
        String previousNewsletterUrl,
        boolean previousAllowed,
        String subscribeMethod,

        // Previous Policy fields
        String previousStrategy,
        int previousFixedCount,
        int previousRecentCount,
        int previousExposureRatio,

        // Publication Status fields
        String status,
        LocalDate suspendedAt,
        String publicationCountry,
        @lombok.With java.util.List<NewsletterTranslationItem> translations,
        @lombok.With java.util.List<String> verificationEmails
) {

    @QueryProjection
    public GetNewsletterResponse(
        Long id,
        String name,
        String description,
        String imageUrl,
        String email,
        String categoryName,

        String mainPageUrl,
        String subscribeUrl,
        String issueCycle,
        int subscriptionCount,
        String sender,
        String previousNewsletterUrl,
        boolean previousAllowed,
        String subscribeMethod,

        String previousStrategy,
        int previousFixedCount,
        int previousRecentCount,
        int previousExposureRatio,

        String status,
        LocalDate suspendedAt,
        String publicationCountry
    ) {
        this(id, name, description, imageUrl, email, categoryName, mainPageUrl, subscribeUrl, issueCycle, subscriptionCount, sender, previousNewsletterUrl, previousAllowed, subscribeMethod, previousStrategy, previousFixedCount, previousRecentCount, previousExposureRatio, status, suspendedAt, publicationCountry, java.util.List.of(), java.util.List.of());
    }
}
