package me.bombom.api.v1.notice.repository;

import me.bombom.api.v1.notice.domain.Notice;
import me.bombom.api.v1.notice.domain.NoticeVisibility;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface NoticeRepository extends JpaRepository<Notice, Long>, CustomNoticeRepository {

    List<Notice> findAllByVisibilityAndUpdatedAtLessThanEqual(NoticeVisibility visibility, LocalDateTime updatedAt);
}
