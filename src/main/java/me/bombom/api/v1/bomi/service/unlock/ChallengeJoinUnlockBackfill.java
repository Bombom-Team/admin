package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ChallengeJoinUnlockBackfill implements BomiUnlockBackfill {

    private final BomiItemUnlockRepository bomiItemUnlockRepository;

    @Override
    public BomiUnlockType type() {
        return BomiUnlockType.CHALLENGE_JOIN;
    }

    @Override
    public void unlockQualifiedMembers(Long itemId, int threshold, LocalDateTime now) {
        bomiItemUnlockRepository.insertIgnoreForStartedChallengeCountAtLeast(itemId, threshold, now.toLocalDate(), now);
    }
}
