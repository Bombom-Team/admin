package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDate;
import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;

public interface BomiUnlockBackfill {

    BomiUnlockType type();

    List<Long> findQualifiedMemberIds(int threshold, LocalDate today);
}
