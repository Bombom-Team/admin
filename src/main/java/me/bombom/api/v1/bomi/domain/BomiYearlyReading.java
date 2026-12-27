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
 * app 서버의 yearly_reading 테이블(지난달까지의 연간 읽은 수) 중 지표 계산에 필요한 컬럼만 매핑한다. admin은 읽기만 한다.
 */
@Entity
@Getter
@Table(name = "yearly_reading")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BomiYearlyReading {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long memberId;

    @Column(nullable = false)
    private int readingYear;

    @Column(nullable = false)
    private int currentCount;

    @Builder
    public BomiYearlyReading(
            Long id,
            Long memberId,
            int readingYear,
            int currentCount
    ) {
        this.id = id;
        this.memberId = memberId;
        this.readingYear = readingYear;
        this.currentCount = currentCount;
    }
}
