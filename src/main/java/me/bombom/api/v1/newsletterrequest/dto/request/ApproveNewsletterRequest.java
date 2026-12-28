package me.bombom.api.v1.newsletterrequest.dto.request;

import me.bombom.api.v1.common.validation.ValidCountryCode;

public record ApproveNewsletterRequest(
        @ValidCountryCode
        String publicationCountry
) {
}
