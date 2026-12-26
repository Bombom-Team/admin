package me.bombom.api.v1.inquiry.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class InquiryRoomDeletedEventListener {

    private final InquiryImageService inquiryImageService;

    // 방 삭제가 커밋된 뒤에만 S3 이미지에 삭제 태그를 붙인다. 실패해도 방 삭제는 되돌리지 않고 로그만 남긴다
    @Async
    @TransactionalEventListener
    public void markImagesDeleted(InquiryRoomDeletedEvent event) {
        try {
            inquiryImageService.markImagesDeleted(event.imageUrls());
        } catch (RuntimeException e) {
            log.warn("[Inquiry] 삭제된 채팅방 이미지 태그 처리 실패: roomId={}", event.roomId(), e);
        }
    }
}
