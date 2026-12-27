package me.bombom.api.v1.bomi.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import me.bombom.api.v1.common.BaseEntity;

/**
 * 회원이 저장한 봄이(app 서버 소유 테이블). admin은 착용 여부 조회와 회수 시 착용 슬롯 비우기에만 쓴다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Bomi extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long memberId;

    @Embedded
    private BomiLook look;

    @Builder
    public Bomi(Long id, @NonNull Long memberId, @NonNull BomiLook look) {
        this.id = id;
        this.memberId = memberId;
        this.look = look;
    }
}
