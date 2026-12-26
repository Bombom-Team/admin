package me.bombom.api.v1.notice.service;

import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.notice.domain.Notice;
import me.bombom.api.v1.notice.domain.NoticeImageAsset;
import me.bombom.api.v1.notice.domain.NoticeImageAssetStatus;
import me.bombom.api.v1.notice.domain.NoticeRepresentative;
import me.bombom.api.v1.notice.domain.NoticeVisibility;
import me.bombom.api.v1.notice.dto.CreateNoticeRequest;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import me.bombom.api.v1.notice.dto.NoticeTranslationItem;
import me.bombom.api.v1.notice.dto.NoticeTranslationPatch;
import me.bombom.api.v1.notice.repository.NoticeTranslationRepository;
import me.bombom.api.v1.notice.domain.NoticeTranslation;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NoticeService {

    private final NoticeTranslationRepository noticeTranslationRepository;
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
                .map(response -> response.withTranslations(noticeTranslationRepository.findAllByNoticeIdOrderByLanguage(id)
                        .stream().map(NoticeTranslationItem::from).toList()))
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
    public CreateNoticeResponse createNotice(CreateNoticeRequest request) {
        CreateNoticeResponse draft = createNotice();
        if (request.translations() != null) {
            for (NoticeTranslationItem item : request.translations()) {
                if (item.title() != null || item.content() != null) {
                    noticeTranslationRepository.save(new NoticeTranslation(draft.noticeId(), item.language(),
                            item.title(), item.content()));
                }
            }
        }
        return draft;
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

        if (request.isRepresentative() != null) {
            applyRepresentative(notice, request.isRepresentative());
        }

        patchTranslations(id, request.translations());
        clearRepresentativeIfNotPublic(notice);

        if (request.referencedImageIds() != null) {
            updateReferencedImages(id, request.distinctReferencedImageIds());
        }
    }

    private void patchTranslations(Long id, List<NoticeTranslationPatch> translations) {
        if (translations == null) {
            return;
        }
        for (NoticeTranslationPatch patch : translations) {
            if (!patch.isTitlePresent() && !patch.isContentPresent()) {
                continue;
            }
            var existing = noticeTranslationRepository.findByNoticeIdAndLanguage(id, patch.language());
            var row = existing.orElseGet(() -> new NoticeTranslation(id, patch.language(), null, null));
            String title = patch.isTitlePresent() ? patch.getTitle() : row.getTitle();
            String content = patch.isContentPresent() ? patch.getContent() : row.getContent();
            if (title == null && content == null) {
                existing.ifPresent(noticeTranslationRepository::delete);
            } else {
                row.update(title, content);
                noticeTranslationRepository.save(row);
            }
        }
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
