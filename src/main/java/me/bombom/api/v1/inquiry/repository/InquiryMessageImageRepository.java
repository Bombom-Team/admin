package me.bombom.api.v1.inquiry.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import me.bombom.api.v1.inquiry.domain.InquiryMessageImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InquiryMessageImageRepository extends JpaRepository<InquiryMessageImage, Long> {

    List<InquiryMessageImage> findByMessageIdInOrderBySortOrderAsc(List<Long> messageIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM InquiryMessageImage i WHERE i.messageId IN :messageIds")
    List<InquiryMessageImage> findAllByMessageIdInForUpdate(@Param("messageIds") List<Long> messageIds);

    void deleteByMessageId(Long messageId);

    @Query("SELECT DISTINCT i.imageUrl FROM InquiryMessageImage i WHERE i.imageUrl IN :imageUrls")
    List<String> findReferencedImageUrls(@Param("imageUrls") List<String> imageUrls);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM InquiryMessageImage i WHERE i.messageId IN :messageIds")
    void deleteAllByMessageIdIn(@Param("messageIds") List<Long> messageIds);
}
