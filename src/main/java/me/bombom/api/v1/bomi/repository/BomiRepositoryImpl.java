package me.bombom.api.v1.bomi.repository;

import static me.bombom.api.v1.bomi.domain.QBomi.bomi;
import static me.bombom.api.v1.bomi.domain.QBomiItemOwnership.bomiItemOwnership;

import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.jpa.JPAExpressions;
import com.querydsl.jpa.impl.JPAQueryFactory;
import com.querydsl.jpa.impl.JPAUpdateClause;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiSlot;

@RequiredArgsConstructor
public class BomiRepositoryImpl implements CustomBomiRepository {

    private final JPAQueryFactory queryFactory;
    private final EntityManager entityManager;

    @Override
    public long countWearers(BomiSlot slot, Long itemId) {
        Long count = queryFactory.select(bomi.count())
                .from(bomi)
                .where(equippedItemId(slot).eq(itemId))
                .fetchOne();
        return count == null ? 0 : count;
    }

    @Override
    public long redressWearers(BomiSlot slot, Long itemId, Long replacementItemId, LocalDateTime now) {
        return redress(slot, itemId, replacementItemId, now, null);
    }

    @Override
    public long redressWearersWithoutOwnership(
            BomiSlot slot,
            Long itemId,
            Long replacementItemId,
            LocalDateTime now
    ) {
        BooleanExpression notOwned = JPAExpressions.selectOne()
                .from(bomiItemOwnership)
                .where(bomiItemOwnership.memberId.eq(bomi.memberId), bomiItemOwnership.itemId.eq(itemId))
                .notExists();
        return redress(slot, itemId, replacementItemId, now, notOwned);
    }

    @Override
    public long redressWearer(Long memberId, BomiSlot slot, Long itemId, Long replacementItemId, LocalDateTime now) {
        return redress(slot, itemId, replacementItemId, now, bomi.memberId.eq(memberId));
    }

    /**
     * replacementItemId가 null이면 슬롯을 비운다.
     */
    private long redress(
            BomiSlot slot,
            Long itemId,
            Long replacementItemId,
            LocalDateTime now,
            BooleanExpression extraCondition
    ) {
        NumberPath<Long> equippedItemId = equippedItemId(slot);
        // 벌크 UPDATE는 영속성 컨텍스트를 거치지 않아, 앞의 변경을 먼저 반영하고 끝나면 비운다
        entityManager.flush();
        JPAUpdateClause update = queryFactory.update(bomi)
                .set(bomi.updatedAt, now)
                .where(equippedItemId.eq(itemId), extraCondition);
        if (replacementItemId == null) {
            update.setNull(equippedItemId);
        } else {
            update.set(equippedItemId, replacementItemId);
        }
        long updatedCount = update.execute();
        entityManager.clear();
        return updatedCount;
    }

    private NumberPath<Long> equippedItemId(BomiSlot slot) {
        return switch (slot) {
            case HAIR -> bomi.look.hairItemId;
            case FACE -> bomi.look.faceItemId;
            case TOP -> bomi.look.topItemId;
            case BOTTOM -> bomi.look.bottomItemId;
            case SHOES -> bomi.look.shoesItemId;
            case HEAD -> bomi.look.headItemId;
            case NECK -> bomi.look.neckItemId;
            case BACK -> bomi.look.backItemId;
            case BODY -> throw new IllegalArgumentException("BODY는 착용 슬롯이 아닙니다");
        };
    }
}
