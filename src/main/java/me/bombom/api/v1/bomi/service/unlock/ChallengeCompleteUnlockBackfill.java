package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.repository.BomiBadgeRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ChallengeCompleteUnlockBackfill implements BomiUnlockBackfill {

    private final BomiBadgeRepository bomiBadgeRepository;

    @Override
    public BomiUnlockType type() {
        return BomiUnlockType.CHALLENGE_COMPLETE;
    }

    @Override
    public List<Long> findQualifiedMemberIds(int threshold, LocalDate today) {
        return bomiBadgeRepository.findMemberIdsWithChallengeBadgeCountAtLeast(threshold);
    }
}
