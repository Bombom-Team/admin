package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StreakDaysUnlockBackfill implements BomiUnlockBackfill {

    private final BomiItemUnlockRepository bomiItemUnlockRepository;

    @Override
    public BomiUnlockType type() {
        return BomiUnlockType.STREAK_DAYS;
    }

    @Override
    public void unlockQualifiedMembers(Long itemId, int threshold, LocalDateTime now) {
        bomiItemUnlockRepository.insertIgnoreForMaxStreakAtLeast(itemId, threshold, now);
    }
}
