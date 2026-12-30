package me.bombom.api.v1.bomi.repository;

import java.util.Optional;
import me.bombom.api.v1.bomi.domain.BomiItemUnlockCondition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BomiItemUnlockConditionRepository extends JpaRepository<BomiItemUnlockCondition, Long> {

    Optional<BomiItemUnlockCondition> findByItemId(Long itemId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM BomiItemUnlockCondition c WHERE c.itemId = :itemId")
    int deleteByItemId(@Param("itemId") Long itemId);
}
