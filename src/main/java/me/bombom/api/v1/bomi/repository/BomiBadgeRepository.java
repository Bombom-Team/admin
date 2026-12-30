package me.bombom.api.v1.bomi.repository;

import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiBadge;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BomiBadgeRepository extends JpaRepository<BomiBadge, Long> {

    @Query("""
            SELECT b.memberId FROM BomiBadge b
            WHERE b.badgeCategory = 'CHALLENGE'
            GROUP BY b.memberId
            HAVING COUNT(b) >= :threshold
            """)
    List<Long> findMemberIdsWithChallengeBadgeCountAtLeast(@Param("threshold") long threshold);

    /**
     * 회원마다 월간 랭킹 메달 수, 최고 연속읽기 배지, 올해 읽은 수를 붙여 고른 지표의 내림차순(가입일만 오래된 순)으로 준다.
     * 올해 읽은 수는 지난달까지의 연간 기록(yearly_reading)과 이번 달 기록(monthly_reading_realtime)을 더한다.
     * 탈퇴하면 member 행이 지워지므로 member 기준으로 탈퇴 회원이 빠진다.
     * sort는 정해진 enum 이름만 바인딩해서 ORDER BY CASE로 고른다. 호출하는 쪽은 Pageable의 정렬을 넘기지 않는다.
     */
    @Query(value = """
            SELECT
                m.id AS memberId,
                m.nickname AS nickname,
                m.email AS email,
                m.created_at AS joinedAt,
                COALESCE(medal.medal_count, 0) AS medalCount,
                COALESCE(medal.gold_count, 0) AS goldMedalCount,
                COALESCE(medal.silver_count, 0) AS silverMedalCount,
                COALESCE(medal.bronze_count, 0) AS bronzeMedalCount,
                COALESCE(streak.best_days, 0) AS bestStreakDays,
                COALESCE(yearly.read_count, 0) AS yearlyReadCount,
                CASE WHEN owned_item.id IS NULL THEN 0 ELSE 1 END AS ownedFlag
            FROM member m
            LEFT JOIN (
                SELECT
                    member_id,
                    COUNT(*) AS medal_count,
                    SUM(CASE WHEN badge_grade = 'GOLD' THEN 1 ELSE 0 END) AS gold_count,
                    SUM(CASE WHEN badge_grade = 'SILVER' THEN 1 ELSE 0 END) AS silver_count,
                    SUM(CASE WHEN badge_grade = 'BRONZE' THEN 1 ELSE 0 END) AS bronze_count
                FROM badge
                WHERE badge_category = 'RANKING'
                GROUP BY member_id
            ) medal ON medal.member_id = m.id
            LEFT JOIN (
                SELECT member_id, MAX(streak_day_count) AS best_days
                FROM badge
                WHERE badge_category = 'STREAK'
                GROUP BY member_id
            ) streak ON streak.member_id = m.id
            LEFT JOIN (
                SELECT counted.member_id, SUM(counted.read_count) AS read_count
                FROM (
                    SELECT member_id, current_count AS read_count
                    FROM yearly_reading
                    WHERE reading_year = :year
                    UNION ALL
                    SELECT member_id, current_count AS read_count
                    FROM monthly_reading_realtime
                ) counted
                GROUP BY counted.member_id
            ) yearly ON yearly.member_id = m.id
            LEFT JOIN bomi_item_ownership owned_item ON owned_item.member_id = m.id
                AND owned_item.item_id = :itemId
            WHERE :name IS NULL OR m.nickname LIKE CONCAT('%', :name, '%')
            ORDER BY
                CASE WHEN :sort = 'MEDAL_COUNT' THEN COALESCE(medal.medal_count, 0) END DESC,
                CASE WHEN :sort = 'BEST_STREAK' THEN COALESCE(streak.best_days, 0) END DESC,
                CASE WHEN :sort = 'YEARLY_READ_COUNT' THEN COALESCE(yearly.read_count, 0) END DESC,
                CASE WHEN :sort = 'JOINED_AT' THEN m.created_at END,
                m.id
            """, countQuery = """
            SELECT COUNT(*)
            FROM member m
            WHERE :name IS NULL OR m.nickname LIKE CONCAT('%', :name, '%')
            """, nativeQuery = true)
    Page<BomiMemberMetricView> findMemberMetrics(
            @Param("sort") String sort,
            @Param("name") String name,
            @Param("itemId") Long itemId,
            @Param("year") int year,
            Pageable pageable
    );
}
