package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDateTime;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import org.springframework.stereotype.Component;

/**
 * 비공개 조건은 누구도 달성하지 않는다.
 */
@Component
public class SecretUnlockBackfill implements BomiUnlockBackfill {

    @Override
    public BomiUnlockType type() {
        return BomiUnlockType.SECRET;
    }

    @Override
    public void unlockQualifiedMembers(Long itemId, int threshold, LocalDateTime now) {
    }
}
