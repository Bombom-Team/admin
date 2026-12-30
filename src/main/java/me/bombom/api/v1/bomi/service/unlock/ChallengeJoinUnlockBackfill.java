package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.challenge.repository.ChallengeParticipantRepository;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ChallengeJoinUnlockBackfill implements BomiUnlockBackfill {

    private final ChallengeParticipantRepository challengeParticipantRepository;

    @Override
    public BomiUnlockType type() {
        return BomiUnlockType.CHALLENGE_JOIN;
    }

    @Override
    public List<Long> findQualifiedMemberIds(int threshold, LocalDate today) {
        return challengeParticipantRepository.findMemberIdsWithStartedChallengeCountAtLeast(threshold, today);
    }
}
