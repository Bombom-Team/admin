package me.bombom.api.v1.inquiry.repository;

import java.util.List;
import me.bombom.api.v1.inquiry.domain.InquiryMessageArrivalNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InquiryMessageArrivalNotificationRepository extends
        JpaRepository<InquiryMessageArrivalNotification, Long> {

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM InquiryMessageArrivalNotification n WHERE n.messageId IN :messageIds")
    void deleteAllByMessageIdIn(@Param("messageIds") List<Long> messageIds);
}
