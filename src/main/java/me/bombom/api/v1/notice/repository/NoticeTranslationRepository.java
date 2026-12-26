package me.bombom.api.v1.notice.repository;

import java.util.Optional;
import java.util.List;
import me.bombom.api.v1.notice.domain.NoticeTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NoticeTranslationRepository extends JpaRepository<NoticeTranslation, Long> {

    List<NoticeTranslation> findAllByNoticeIdOrderByLanguage(Long id);

    Optional<NoticeTranslation> findByNoticeIdAndLanguage(Long noticeId, String language);
}
