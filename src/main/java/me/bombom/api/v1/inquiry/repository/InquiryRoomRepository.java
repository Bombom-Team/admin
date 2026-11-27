package me.bombom.api.v1.inquiry.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import me.bombom.api.v1.inquiry.domain.InquiryRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InquiryRoomRepository extends JpaRepository<InquiryRoom, Long>, CustomInquiryRoomRepository {

    boolean existsByCategoryId(Long categoryId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM InquiryRoom r WHERE r.id = :id")
    Optional<InquiryRoom> findByIdForUpdate(@Param("id") Long id);
}
