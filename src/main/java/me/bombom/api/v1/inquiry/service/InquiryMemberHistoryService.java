package me.bombom.api.v1.inquiry.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.article.dto.ArticleSummary;
import me.bombom.api.v1.article.repository.ArticleRepository;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.inquiry.domain.InquiryCategory;
import me.bombom.api.v1.inquiry.domain.InquiryRoom;
import me.bombom.api.v1.inquiry.dto.response.HistoryArticleResponse;
import me.bombom.api.v1.inquiry.dto.response.HistoryInquiryResponse;
import me.bombom.api.v1.inquiry.dto.response.HistoryMemberResponse;
import me.bombom.api.v1.inquiry.dto.response.HistorySubscriptionResponse;
import me.bombom.api.v1.inquiry.dto.response.InquiryMemberHistoryResponse;
import me.bombom.api.v1.inquiry.repository.InquiryCategoryRepository;
import me.bombom.api.v1.inquiry.repository.InquiryRoomRepository;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.repository.MemberRepository;
import me.bombom.api.v1.newsletter.domain.Newsletter;
import me.bombom.api.v1.newsletter.repository.NewsletterRepository;
import me.bombom.api.v1.subscribe.domain.Subscribe;
import me.bombom.api.v1.subscribe.domain.SubscribeStatus;
import me.bombom.api.v1.subscribe.repository.SubscribeRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InquiryMemberHistoryService {

    private static final int RECENT_ARTICLE_LIMIT = 10;

    private final InquiryRoomRepository inquiryRoomRepository;
    private final InquiryCategoryRepository inquiryCategoryRepository;
    private final MemberRepository memberRepository;
    private final SubscribeRepository subscribeRepository;
    private final ArticleRepository articleRepository;
    private final NewsletterRepository newsletterRepository;

    public InquiryMemberHistoryResponse getMemberHistory(Long roomId) {
        InquiryRoom room = getRoomById(roomId);
        if (room.getMemberId() == null) {
            return InquiryMemberHistoryResponse.empty();
        }
        return memberRepository.findById(room.getMemberId())
                .map(member -> createHistory(member, room))
                .orElseGet(InquiryMemberHistoryResponse::empty);
    }

    private InquiryMemberHistoryResponse createHistory(Member member, InquiryRoom room) {
        List<Subscribe> subscribes = subscribeRepository.findAllByMemberIdAndStatusOrderByCreatedAtDescIdDesc(
                member.getId(), SubscribeStatus.SUBSCRIBED);
        List<ArticleSummary> articles = articleRepository.findRecentSummariesByMemberId(
                member.getId(), PageRequest.of(0, RECENT_ARTICLE_LIMIT));
        List<InquiryRoom> previousRooms = inquiryRoomRepository.findTop5ByMemberIdAndIdNotOrderByCreatedAtDescIdDesc(
                member.getId(), room.getId());
        Map<Long, String> newsletterNames = findNewsletterNames(subscribes, articles);
        Map<Long, String> categoryNames = findCategoryNames(previousRooms);

        return new InquiryMemberHistoryResponse(
                HistoryMemberResponse.from(member),
                subscribes.stream()
                        .map(subscribe -> HistorySubscriptionResponse.of(
                                subscribe, newsletterNames.get(subscribe.getNewsletterId())))
                        .toList(),
                articles.stream()
                        .map(article -> HistoryArticleResponse.of(
                                article, newsletterNames.get(article.newsletterId())))
                        .toList(),
                previousRooms.stream()
                        .map(previousRoom -> HistoryInquiryResponse.of(
                                previousRoom, getCategoryName(categoryNames, previousRoom.getCategoryId())))
                        .toList());
    }

    // 구독과 아티클의 뉴스레터를 모아 한 번에 조회한다
    private Map<Long, String> findNewsletterNames(List<Subscribe> subscribes, List<ArticleSummary> articles) {
        List<Long> newsletterIds = Stream.concat(
                        subscribes.stream().map(Subscribe::getNewsletterId),
                        articles.stream().map(ArticleSummary::newsletterId))
                .distinct()
                .toList();
        if (newsletterIds.isEmpty()) {
            return Map.of();
        }
        return newsletterRepository.findAllById(newsletterIds)
                .stream()
                .collect(Collectors.toMap(Newsletter::getId, Newsletter::getName));
    }

    private Map<Long, String> findCategoryNames(List<InquiryRoom> rooms) {
        List<Long> categoryIds = rooms.stream()
                .map(InquiryRoom::getCategoryId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        return inquiryCategoryRepository.findAllById(categoryIds)
                .stream()
                .collect(Collectors.toMap(InquiryCategory::getId, InquiryCategory::getName));
    }

    // 카테고리가 없는 방은 이름 없이 응답한다
    private String getCategoryName(Map<Long, String> categoryNames, Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        return categoryNames.get(categoryId);
    }

    private InquiryRoom getRoomById(Long roomId) {
        return inquiryRoomRepository.findById(roomId)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext(ErrorContextKeys.ENTITY_TYPE, "inquiryRoom"));
    }
}
