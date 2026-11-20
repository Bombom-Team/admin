package me.bombom.api.v1.notice.service;

import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.notice.domain.Notice;
import me.bombom.api.v1.notice.domain.NoticeImageAsset;
import me.bombom.api.v1.notice.domain.NoticeImageAssetStatus;
import me.bombom.api.v1.notice.domain.NoticeRepresentative;
import me.bombom.api.v1.notice.domain.NoticeVisibility;
import me.bombom.api.v1.notice.dto.CreateNoticeResponse;
import me.bombom.api.v1.notice.dto.GetNoticeDetailResponse;
import me.bombom.api.v1.notice.dto.GetNoticeResponse;
import me.bombom.api.v1.notice.dto.GetNoticesRequest;
import me.bombom.api.v1.notice.dto.UpdateNoticeRequest;
import me.bombom.api.v1.notice.repository.NoticeImageAssetRepository;
import me.bombom.api.v1.notice.repository.NoticeRepresentativeRepository;
import me.bombom.api.v1.notice.repository.NoticeRepository;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NoticeService {

    private static final long PRIVATE_NOTICE_RETENTION_DAYS = 30;

    private final Clock clock;
    private final NoticeRepository noticeRepository;
    private final NoticeImageAssetRepository noticeImageAssetRepository;
    private final NoticeRepresentativeRepository noticeRepresentativeRepository;

    public Page<GetNoticeResponse> getNotices(GetNoticesRequest request, Pageable pageable) {
        return noticeRepository.findNotices(request, pageable);
    }

    public GetNoticeDetailResponse getNotice(Long id) {
        return noticeRepository.findById(id)
                .map(GetNoticeDetailResponse::from)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext(ErrorContextKeys.ENTITY_TYPE, "notice")
                        .addContext(ErrorContextKeys.NOTICE_ID, id)
                        .addContext(ErrorContextKeys.OPERATION, "NoticeService#getNotice - findById"));
    }

    @Transactional
    public CreateNoticeResponse createNotice() {
        Notice notice = Notice.builder()
                .visibility(NoticeVisibility.PRIVATE)
                .build();
        return CreateNoticeResponse.from(noticeRepository.save(notice));
    }

    @Transactional
    public void updateNotice(Long id, UpdateNoticeRequest request) {
        request.validate();

        Notice notice = noticeRepository.findById(id)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext(ErrorContextKeys.ENTITY_TYPE, "notice")
                        .addContext(ErrorContextKeys.OPERATION, "NoticeService#updateNotice - findById")
                        .addContext(ErrorContextKeys.NOTICE_ID, id));

        notice.update(
            request.title(),
            request.content(),
            request.noticeCategory(),
            request.visibility()
        );

        validatePublishable(notice);

        if (request.isRepresentative() != null) {
            applyRepresentative(notice, request.isRepresentative());
        }

        clearRepresentativeIfNotPublic(notice);

        if (request.referencedImageIds() != null) {
            updateReferencedImages(id, request.distinctReferencedImageIds());
        }
    }

    @Transactional
    public void deleteExpiredPrivateNotices() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Notice> expiredNotices = noticeRepository.findAllByVisibilityAndUpdatedAtLessThanEqual(
                NoticeVisibility.PRIVATE,
                now.minusDays(PRIVATE_NOTICE_RETENTION_DAYS)
        );
        if (expiredNotices.isEmpty()) {
            return;
        }

        // TODO: S3 delete 지원이 추가되면 DELETE_PENDING 자산의 실제 객체 삭제 수행
        List<Long> expiredNoticeIds = expiredNotices.stream()
                .map(Notice::getId)
                .toList();
        for (NoticeImageAsset noticeImage : noticeImageAssetRepository.findAllByNoticeIdIn(expiredNoticeIds)) {
            noticeImage.markDeletePending(now);
        }

        noticeRepository.deleteAll(expiredNotices);
        log.info("만료된 비공개 공지사항 삭제 완료 - deletedCount={}", expiredNotices.size());
    }

    private void validatePublishable(Notice notice) {
        if (notice.getVisibility() == NoticeVisibility.PRIVATE) {
            return;
        }

        if (hasBlankTitle(notice)) {
            throw new CIllegalArgumentException(ErrorDetail.BLANK_NOT_ALLOWED)
                    .addContext("field", "title")
                    .addContext(ErrorContextKeys.NOTICE_ID, notice.getId());
        }
    }

    private boolean hasBlankTitle(Notice notice) {
        return notice.getTitle() == null || notice.getTitle().isBlank();
    }

    private void applyRepresentative(Notice notice, boolean isRepresentative) {
        if (!isRepresentative) {
            noticeRepresentativeRepository.deleteByNotice_Id(notice.getId());
            return;
        }

        validateRepresentable(notice);

        noticeRepresentativeRepository.findById(NoticeRepresentative.SINGLETON_ID)
                .ifPresentOrElse(
                        representative -> representative.changeTo(notice),
                        () -> noticeRepresentativeRepository.save(NoticeRepresentative.of(notice)));
    }

    private void clearRepresentativeIfNotPublic(Notice notice) {
        if (notice.getVisibility() == NoticeVisibility.PUBLIC) {
            return;
        }

        noticeRepresentativeRepository.deleteByNotice_Id(notice.getId());
    }

    private void validateRepresentable(Notice notice) {
        if (notice.getVisibility() == NoticeVisibility.PUBLIC) {
            return;
        }

        throw new CIllegalArgumentException(ErrorDetail.PRIVATE_NOTICE_NOT_REPRESENTABLE)
                .addContext("field", "isRepresentative")
                .addContext(ErrorContextKeys.NOTICE_ID, notice.getId());
    }

    private void updateReferencedImages(Long noticeId, List<Long> referencedImageIds) {
        List<NoticeImageAsset> referencedImages = findValidatedReferencedImages(noticeId, referencedImageIds);
        List<NoticeImageAsset> attachedImages = noticeImageAssetRepository.findAllByNoticeIdAndStatus(
                noticeId,
                NoticeImageAssetStatus.ATTACHED
        );

        for (NoticeImageAsset referencedImage : referencedImages) {
            referencedImage.attach();
        }

        Set<Long> referencedImageIdSet = Set.copyOf(referencedImageIds);
        LocalDateTime deleteRequestedAt = LocalDateTime.now(clock);
        for (NoticeImageAsset attachedImage : attachedImages) {
            boolean isReferencedImage = referencedImageIdSet.contains(attachedImage.getId());
            if (isReferencedImage) {
                continue;
            }

            attachedImage.markDeletePending(deleteRequestedAt);
        }
    }

    private List<NoticeImageAsset> findValidatedReferencedImages(Long noticeId, List<Long> referencedImageIds) {
        if (referencedImageIds.isEmpty()) {
            return List.of();
        }

        List<NoticeImageAsset> referencedImages = noticeImageAssetRepository.findAllByIdIn(referencedImageIds);
        if (referencedImages.size() != referencedImageIds.size()) {
            throw new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                    .addContext(ErrorContextKeys.ENTITY_TYPE, "noticeImageAsset")
                    .addContext(ErrorContextKeys.NOTICE_ID, referencedImageIds.stream()
                            .map(String::valueOf)
                            .collect(Collectors.joining(",")))
                    .addContext(ErrorContextKeys.OPERATION,
                            "NoticeService#findValidatedReferencedImages - findAllByIdIn");
        }

        boolean containsForeignImage = referencedImages.stream()
                .anyMatch(image -> !image.getNoticeId().equals(noticeId));

        if (containsForeignImage) {
            throw new CIllegalArgumentException(ErrorDetail.NOTICE_IMAGE_NOT_REGISTERED)
                    .addContext("field", "referencedImageIds")
                    .addContext(ErrorContextKeys.NOTICE_ID, noticeId);
        }

        return referencedImages;
    }

    @Transactional
    public void deleteNotice(@Positive(message = "id는 1 이상의 값이어야 합니다.") Long id) {
        if (!noticeRepository.existsById(id)) {
            throw new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                    .addContext(ErrorContextKeys.ENTITY_TYPE, "notice")
                    .addContext(ErrorContextKeys.NOTICE_ID, id)
                    .addContext(ErrorContextKeys.OPERATION, "NoticeService#deleteNotice - existsById");
        }

        // TODO: S3 delete 지원이 추가되면 DELETE_PENDING 자산의 실제 객체 삭제 수행
        LocalDateTime deleteRequestedAt = LocalDateTime.now(clock);
        for (NoticeImageAsset noticeImage : noticeImageAssetRepository.findAllByNoticeId(id)) {
            noticeImage.markDeletePending(deleteRequestedAt);
        }

        noticeRepository.deleteById(id);
    }
}
