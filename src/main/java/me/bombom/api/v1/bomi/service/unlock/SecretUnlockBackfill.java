package me.bombom.api.v1.bomi.service.unlock;

import java.time.LocalDate;
import java.util.List;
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
    public List<Long> findQualifiedMemberIds(int threshold, LocalDate today) {
        return List.of();
    }
}
