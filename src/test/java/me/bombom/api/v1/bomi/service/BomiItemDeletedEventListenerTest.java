package me.bombom.api.v1.bomi.service;

import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import org.junit.jupiter.api.Test;

class BomiItemDeletedEventListenerTest {

    private final BomiImageStorage bomiImageStorage = mock(BomiImageStorage.class);
    private final BomiItemDeletedEventListener listener = new BomiItemDeletedEventListener(bomiImageStorage);

    @Test
    void 이미지_하나의_태그_처리가_실패해도_나머지_이미지는_계속_처리한다() {
        // given
        willThrow(new RuntimeException("태그 실패")).given(bomiImageStorage).markDeleted("first.avif");

        // when
        listener.markImagesDeleted(new BomiItemDeletedEvent(1L, List.of("first.avif", "second.avif")));

        // then
        verify(bomiImageStorage).markDeleted("second.avif");
    }
}
