package me.bombom.api.v1.bomi.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class BomiItemDeletedEventListener {

    private final BomiImageStorage bomiImageStorage;

    // 아이템 삭제가 커밋된 뒤에만 S3 이미지에 삭제 태그를 붙인다. 실패해도 삭제는 되돌리지 않고 로그만 남긴다
    @Async
    @TransactionalEventListener
    public void markImagesDeleted(BomiItemDeletedEvent event) {
        for (String imageUrl : event.imageUrls()) {
            try {
                bomiImageStorage.markDeleted(imageUrl);
            } catch (RuntimeException e) {
                log.warn("[Bomi] 삭제된 아이템 이미지 태그 처리 실패: itemId={}, imageUrl={}", event.itemId(), imageUrl, e);
            }
        }
    }
}
