package me.bombom.api.v1.inquiry.repository;

import java.util.List;
import me.bombom.api.v1.inquiry.domain.InquiryMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InquiryMessageRepository extends JpaRepository<InquiryMessage, Long>, CustomInquiryMessageRepository {

    // 엔티티의 @SQLRestriction(deleted_at IS NULL)을 피해서 soft delete된 메시지까지 포함하기 위해 네이티브 쿼리를 쓴다
    // FOR UPDATE로 방의 메시지 범위를 잠가, 삭제가 끝날 때까지 이 방에 새 메시지가 들어오지 못하게 한다
    @Query(value = "SELECT id FROM inquiry_message WHERE room_id = :roomId FOR UPDATE", nativeQuery = true)
    List<Long> findAllIdsIncludingDeletedByRoomIdForUpdate(@Param("roomId") Long roomId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM inquiry_message WHERE room_id = :roomId", nativeQuery = true)
    void deleteAllIncludingDeletedByRoomId(@Param("roomId") Long roomId);
}
