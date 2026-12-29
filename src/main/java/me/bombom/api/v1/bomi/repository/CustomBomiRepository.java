package me.bombom.api.v1.bomi.repository;

import java.time.LocalDateTime;
import me.bombom.api.v1.bomi.domain.BomiSlot;

public interface CustomBomiRepository {

    long countWearers(BomiSlot slot, Long itemId);

    long redressWearers(BomiSlot slot, Long itemId, Long replacementItemId, LocalDateTime now);

    long redressWearersWithoutOwnership(BomiSlot slot, Long itemId, Long replacementItemId, LocalDateTime now);

    long redressWearer(Long memberId, BomiSlot slot, Long itemId, Long replacementItemId, LocalDateTime now);
}
