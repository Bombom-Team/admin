package me.bombom.api.v1.bomi.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * app 서버의 continue_reading_realtime 테이블 중 연속 읽기 해금 판단에 필요한 컬럼만 매핑한다. admin은 읽기만 한다.
 */
@Entity
@Getter
@Table(name = "continue_reading_realtime")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BomiContinueReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long memberId;

    @Column(nullable = false)
    private int maxDayCount;

    @Builder
    public BomiContinueReading(Long id, Long memberId, int maxDayCount) {
        this.id = id;
        this.memberId = memberId;
        this.maxDayCount = maxDayCount;
    }
}
