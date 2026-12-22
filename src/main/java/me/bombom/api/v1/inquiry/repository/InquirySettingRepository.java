package me.bombom.api.v1.inquiry.repository;

import java.util.Optional;
import me.bombom.api.v1.inquiry.domain.InquirySetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InquirySettingRepository extends JpaRepository<InquirySetting, Long> {

    // 설정은 한 행만 쓴다. app 서버와 같은 기준(가장 작은 id)으로 읽는다
    Optional<InquirySetting> findTopByOrderById();
}
