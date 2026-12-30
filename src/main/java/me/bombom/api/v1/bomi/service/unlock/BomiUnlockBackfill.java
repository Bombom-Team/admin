package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDateTime;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;

public interface BomiUnlockBackfill {

    BomiUnlockType type();

    void unlockQualifiedMembers(Long itemId, int threshold, LocalDateTime now);
}
