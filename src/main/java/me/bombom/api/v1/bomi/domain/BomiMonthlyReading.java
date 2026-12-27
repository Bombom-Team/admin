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
 * app 서버의 monthly_reading_realtime 테이블(이번 달 읽은 수) 중 지표 계산에 필요한 컬럼만 매핑한다. admin은 읽기만 한다.
 */
@Entity
@Getter
@Table(name = "monthly_reading_realtime")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BomiMonthlyReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long memberId;

    @Column(nullable = false)
    private int currentCount;

    @Builder
    public BomiMonthlyReading(Long id, Long memberId, int currentCount) {
        this.id = id;
        this.memberId = memberId;
        this.currentCount = currentCount;
    }
}
