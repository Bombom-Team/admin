package me.bombom.api.v1.inquiry.controller;

import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.inquiry.dto.response.InquiryMemberHistoryResponse;
import me.bombom.api.v1.inquiry.service.InquiryMemberHistoryService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/api/v1/inquiries/rooms")
public class InquiryMemberHistoryController implements InquiryMemberHistoryControllerApi {

    private final InquiryMemberHistoryService inquiryMemberHistoryService;

    @Override
    @GetMapping("/{roomId}/member-history")
    public InquiryMemberHistoryResponse getMemberHistory(@PathVariable @Positive Long roomId) {
        return inquiryMemberHistoryService.getMemberHistory(roomId);
    }
}
