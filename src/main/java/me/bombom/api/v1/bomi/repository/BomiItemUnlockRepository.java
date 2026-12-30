package me.bombom.api.v1.bomi.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import me.bombom.api.v1.bomi.domain.BomiItemUnlock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 소급 지급 쿼리는 회원 서버의 판단 쿼리와 같은 기준을 전체 회원에게 적용한다. 판단 기준을 바꾸면 회원 서버도 함께 바꾼다.
 */
public interface BomiItemUnlockRepository extends JpaRepository<BomiItemUnlock, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM BomiItemUnlock u WHERE u.itemId = :itemId")
    void deleteAllByItemId(@Param("itemId") Long itemId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT IGNORE INTO bomi_item_unlock (member_id, item_id, created_at, updated_at)
            SELECT c.member_id, :itemId, :now, :now
            FROM continue_reading_realtime c
            JOIN member m ON m.id = c.member_id
            WHERE c.max_day_count >= :threshold
            """, nativeQuery = true)
    int insertIgnoreForMaxStreakAtLeast(
            @Param("itemId") Long itemId,
            @Param("threshold") int threshold,
            @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT IGNORE INTO bomi_item_unlock (member_id, item_id, created_at, updated_at)
            SELECT p.member_id, :itemId, :now, :now
            FROM challenge_participant p
            JOIN challenge c ON c.id = p.challenge_id
            JOIN member m ON m.id = p.member_id
            WHERE c.start_date <= :today
            GROUP BY p.member_id
            HAVING COUNT(*) >= :threshold
            """, nativeQuery = true)
    int insertIgnoreForStartedChallengeCountAtLeast(
            @Param("itemId") Long itemId,
            @Param("threshold") int threshold,
            @Param("today") LocalDate today,
            @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT IGNORE INTO bomi_item_unlock (member_id, item_id, created_at, updated_at)
            SELECT b.member_id, :itemId, :now, :now
            FROM badge b
            JOIN member m ON m.id = b.member_id
            WHERE b.badge_category = 'CHALLENGE'
            GROUP BY b.member_id
            HAVING COUNT(*) >= :threshold
            """, nativeQuery = true)
    int insertIgnoreForChallengeBadgeCountAtLeast(
            @Param("itemId") Long itemId,
            @Param("threshold") int threshold,
            @Param("now") LocalDateTime now
    );
}
