package me.bombom.api.v1.bomi.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiItemOwnership;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BomiItemOwnershipRepository extends JpaRepository<BomiItemOwnership, Long> {

    List<BomiItemOwnership> findAllByItemIdAndMemberIdIn(Long itemId, Collection<Long> memberIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT IGNORE INTO bomi_item_ownership (member_id, item_id, created_at, updated_at)
            SELECT m.id, :itemId, :now, :now FROM member m
            WHERE m.id IN (:memberIds)
            """, nativeQuery = true)
    int insertIgnore(
            @Param("itemId") Long itemId,
            @Param("memberIds") Collection<Long> memberIds,
            @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            DELETE FROM BomiItemOwnership o
            WHERE o.itemId = :itemId
              AND o.memberId = :memberId
            """)
    void deleteByItemIdAndMemberId(@Param("itemId") Long itemId, @Param("memberId") Long memberId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            DELETE FROM BomiItemOwnership o
            WHERE o.itemId = :itemId
            """)
    int deleteAllByItemId(@Param("itemId") Long itemId);

    @Query("""
            SELECT o.itemId AS itemId, COUNT(o) AS ownerCount
            FROM BomiItemOwnership o
            JOIN Member m ON m.id = o.memberId
            GROUP BY o.itemId
            """)
    List<BomiItemOwnerCount> countOwnersByItem();

    /**
     * 아이템 보유자를 부여일 최신순으로 준다. 탈퇴하면 member 행이 지워지므로 JOIN으로 탈퇴 회원이 빠진다.
     */
    @Query(value = """
            SELECT
                o.memberId AS memberId,
                m.nickname AS nickname,
                m.email AS email,
                o.createdAt AS grantedAt,
                CASE
                    WHEN b.look.hairItemId = :itemId OR b.look.faceItemId = :itemId OR b.look.topItemId = :itemId
                        OR b.look.bottomItemId = :itemId OR b.look.shoesItemId = :itemId
                        OR b.look.headItemId = :itemId OR b.look.neckItemId = :itemId OR b.look.backItemId = :itemId THEN true
                    ELSE false
                END AS isEquipped
            FROM BomiItemOwnership o
            JOIN Member m ON m.id = o.memberId
            LEFT JOIN Bomi b ON b.memberId = o.memberId
            WHERE o.itemId = :itemId
            ORDER BY o.createdAt DESC, o.id DESC
            """, countQuery = """
            SELECT COUNT(o)
            FROM BomiItemOwnership o
            JOIN Member m ON m.id = o.memberId
            WHERE o.itemId = :itemId
            """)
    Page<BomiItemOwnerView> findOwners(@Param("itemId") Long itemId, Pageable pageable);
}
