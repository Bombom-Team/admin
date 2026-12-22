package me.bombom.api.v1.inquiry.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquirySettingRequest;
import me.bombom.api.v1.inquiry.dto.response.InquirySettingResponse;
import me.bombom.api.v1.inquiry.service.InquirySettingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/api/v1/inquiries/settings")
public class InquirySettingController implements InquirySettingControllerApi {

    private final InquirySettingService inquirySettingService;

    @Override
    @GetMapping
    public InquirySettingResponse getSetting() {
        return inquirySettingService.getSetting();
    }

    @Override
    @PatchMapping
    public void updateSetting(@Valid @RequestBody UpdateInquirySettingRequest request) {
        inquirySettingService.updateSetting(request);
    }
}
