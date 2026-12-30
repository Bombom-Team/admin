package me.bombom.api.v1.bomi.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemUnlockCondition;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockRepository;
import me.bombom.api.v1.bomi.service.unlock.BomiUnlockBackfill;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BomiUnlockBackfillService {

    private static final int INSERT_CHUNK_SIZE = 1000;

    private final Map<BomiUnlockType, BomiUnlockBackfill> backfills;
    private final BomiItemUnlockRepository bomiItemUnlockRepository;
    private final BomiItemOwnershipRepository bomiItemOwnershipRepository;
    private final Clock clock;

    public BomiUnlockBackfillService(
            List<BomiUnlockBackfill> backfills,
            BomiItemUnlockRepository bomiItemUnlockRepository,
            BomiItemOwnershipRepository bomiItemOwnershipRepository,
            Clock clock
    ) {
        this.backfills = backfills.stream()
                .collect(Collectors.toMap(BomiUnlockBackfill::type, Function.identity()));
        this.bomiItemUnlockRepository = bomiItemUnlockRepository;
        this.bomiItemOwnershipRepository = bomiItemOwnershipRepository;
        this.clock = clock;
    }

    /**
     * 조건을 이미 달성한 회원에게 해금 기록과 보유를 만들고, 이번에 새로 보유하게 된 회원 수를 돌려준다. 비공개 아이템은 회원 서버도 판단하지 않으므로 지급하지 않는다.
     */
    @Transactional
    public int backfill(BomiItem item, BomiItemUnlockCondition condition) {
        if (!item.isVisible()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<Long> memberIds = backfills.get(condition.getType())
                .findQualifiedMemberIds(condition.getThreshold(), now.toLocalDate());
        int grantedCount = 0;
        for (int from = 0; from < memberIds.size(); from += INSERT_CHUNK_SIZE) {
            List<Long> chunk = memberIds.subList(from, Math.min(from + INSERT_CHUNK_SIZE, memberIds.size()));
            bomiItemUnlockRepository.insertIgnore(item.getId(), chunk, now);
            grantedCount += bomiItemOwnershipRepository.insertIgnore(item.getId(), chunk, now);
        }
        return grantedCount;
    }
}
