package me.bombom.api.v1.bomi.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BomiItemRepository extends JpaRepository<BomiItem, Long> {

    /**
     * 아이템 행을 잠그고 읽는다(SELECT ... FOR UPDATE). 같은 아이템의 부여·회수를 한 번에 하나씩 처리해,
     * 동시에 같은 회원에게 부여해도 보유 행의 유니크 키(member_id, item_id)가 겹치지 않게 한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM BomiItem i WHERE i.id = :id")
    Optional<BomiItem> findByIdForUpdate(@Param("id") Long id);

    /**
     * 같은 슬롯에 동시에 아이템을 추가할 때 표시 순서가 겹치지 않도록 슬롯의 아이템 행을 잠그고 읽는다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM BomiItem i WHERE i.slot = :slot")
    List<BomiItem> findAllBySlotForUpdate(@Param("slot") BomiSlot slot);

    @Query("""
            SELECT i
            FROM BomiItem i
            WHERE i.slot = :slot
              AND i.isDefault = true
              AND i.isVisible = true
            ORDER BY i.id
            """)
    List<BomiItem> findAllVisibleDefaultBySlot(@Param("slot") BomiSlot slot);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM BomiItem i WHERE i.id = :id")
    void deleteByIdDirectly(@Param("id") Long id);
}
