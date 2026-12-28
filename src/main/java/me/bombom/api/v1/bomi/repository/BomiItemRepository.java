package me.bombom.api.v1.bomi.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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
     * 슬롯 안의 가장 큰 표시 순서. 슬롯에 아이템이 없으면 0이다.
     */
    @Query("SELECT COALESCE(MAX(i.displayOrder), 0) FROM BomiItem i WHERE i.slot = :slot")
    int findMaxDisplayOrder(@Param("slot") BomiSlot slot);
}
