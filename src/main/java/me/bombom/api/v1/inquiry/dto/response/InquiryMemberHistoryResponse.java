package me.bombom.api.v1.inquiry.dto.response;

import java.util.List;

public record InquiryMemberHistoryResponse(
        HistoryMemberResponse member,
        List<HistorySubscriptionResponse> subscriptions,
        List<HistoryArticleResponse> recentArticles,
        List<HistoryInquiryResponse> previousInquiries
) {

    // 비회원 방이거나 탈퇴해 회원 정보가 없을 때
    public static InquiryMemberHistoryResponse empty() {
        return new InquiryMemberHistoryResponse(null, List.of(), List.of(), List.of());
    }
}
