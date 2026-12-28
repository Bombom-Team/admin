package me.bombom.api.v1.bomi.repository;

import java.time.LocalDateTime;
import me.bombom.api.v1.bomi.domain.Bomi;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BomiRepository extends JpaRepository<Bomi, Long>, CustomBomiRepository {

    /**
     * 회원이 이 아이템을 착용 중이면 그 슬롯만 비운다. 특별 아이템은 선택 슬롯(머리·목·등)에만 있다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Bomi b
            SET b.look.headItemId = CASE WHEN b.look.headItemId = :itemId THEN NULL ELSE b.look.headItemId END,
                b.look.neckItemId = CASE WHEN b.look.neckItemId = :itemId THEN NULL ELSE b.look.neckItemId END,
                b.look.backItemId = CASE WHEN b.look.backItemId = :itemId THEN NULL ELSE b.look.backItemId END,
                b.updatedAt = :now
            WHERE b.memberId = :memberId
            """)
    void clearEquippedItem(
            @Param("memberId") Long memberId,
            @Param("itemId") Long itemId,
            @Param("now") LocalDateTime now
    );
}
