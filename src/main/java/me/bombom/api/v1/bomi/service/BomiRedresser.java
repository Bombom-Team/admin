package me.bombom.api.v1.bomi.service;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.bomi.repository.BomiRepository;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import org.springframework.stereotype.Component;

/**
 * 회원이 더 이상 입을 수 없는 아이템을 벗긴다. 필수 슬롯은 그 슬롯의 공개된 기본 아이템으로 갈아입히고, 선택 슬롯은 비운다.
 */
@Component
@RequiredArgsConstructor
public class BomiRedresser {

    private final BomiItemRepository bomiItemRepository;
    private final BomiRepository bomiRepository;
    private final Clock clock;

    public long redressAllWearers(BomiItem item) {
        return bomiRepository.redressWearers(
                item.getSlot(),
                item.getId(),
                findReplacementItemId(item.getSlot()),
                LocalDateTime.now(clock)
        );
    }

    /**
     * 기본 아이템을 특별로 바꿀 때 쓴다. 예전에 특별이었을 때 부여받아 보유 기록이 남아 있는 회원은 그대로 입는다.
     */
    public long redressWearersWithoutOwnership(BomiItem item) {
        return bomiRepository.redressWearersWithoutOwnership(
                item.getSlot(),
                item.getId(),
                findReplacementItemId(item.getSlot()),
                LocalDateTime.now(clock)
        );
    }

    public void redressWearer(BomiItem item, Long memberId) {
        bomiRepository.redressWearer(
                memberId,
                item.getSlot(),
                item.getId(),
                findReplacementItemId(item.getSlot()),
                LocalDateTime.now(clock)
        );
    }

    private Long findReplacementItemId(BomiSlot slot) {
        if (!slot.isRequired()) {
            return null;
        }
        return bomiItemRepository.findAllVisibleDefaultBySlot(slot)
                .stream()
                .findFirst()
                .map(BomiItem::getId)
                .orElseThrow(() -> new CServerErrorException(ErrorDetail.INTERNAL_SERVER_ERROR)
                        .addContext("slot", slot)
                        .addContext(ErrorContextKeys.REASON, "필수 슬롯에 공개된 기본 아이템이 없어 갈아입힐 수 없습니다"));
    }
}
