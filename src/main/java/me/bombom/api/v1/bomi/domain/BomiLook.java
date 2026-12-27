package me.bombom.api.v1.bomi.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 봄이의 모습: 포즈와 슬롯별로 착용한 아이템 id. app 서버의 BomiLook과 같은 컬럼에 매핑한다.
 * 착용 규칙 검증은 app 서버가 맡고, admin은 읽기와 회수 시 슬롯 비우기만 한다.
 */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BomiLook {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BomiPose pose;

    @Column(nullable = false)
    private Long hairItemId;

    @Column(nullable = false)
    private Long faceItemId;

    @Column(nullable = false)
    private Long topItemId;

    @Column(nullable = false)
    private Long bottomItemId;

    @Column(nullable = false)
    private Long shoesItemId;

    private Long headItemId;

    private Long neckItemId;

    private Long backItemId;

    @Builder
    public BomiLook(
            BomiPose pose,
            Long hairItemId,
            Long faceItemId,
            Long topItemId,
            Long bottomItemId,
            Long shoesItemId,
            Long headItemId,
            Long neckItemId,
            Long backItemId
    ) {
        this.pose = pose;
        this.hairItemId = hairItemId;
        this.faceItemId = faceItemId;
        this.topItemId = topItemId;
        this.bottomItemId = bottomItemId;
        this.shoesItemId = shoesItemId;
        this.headItemId = headItemId;
        this.neckItemId = neckItemId;
        this.backItemId = backItemId;
    }
}
