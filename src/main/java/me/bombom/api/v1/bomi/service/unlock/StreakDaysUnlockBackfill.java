package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.repository.BomiContinueReadingRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class StreakDaysUnlockBackfill implements BomiUnlockBackfill {

    private final BomiContinueReadingRepository bomiContinueReadingRepository;

    @Override
    public BomiUnlockType type() {
        return BomiUnlockType.STREAK_DAYS;
    }

    @Override
    public List<Long> findQualifiedMemberIds(int threshold, LocalDate today) {
        return bomiContinueReadingRepository.findMemberIdsWithMaxDayCountAtLeast(threshold);
    }
}
