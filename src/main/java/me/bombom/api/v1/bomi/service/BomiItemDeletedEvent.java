package me.bombom.api.v1.bomi.service;

import java.util.List;

public record BomiItemDeletedEvent(
        Long itemId,
        List<String> imageUrls
) {
}
