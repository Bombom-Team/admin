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
 * app 서버의 badge 테이블 중 봄이 부여 지표 계산에 필요한 컬럼만 매핑한다. admin은 읽기만 한다.
 */
@Entity
@Getter
@Table(name = "badge")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BomiBadge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 20)
    private String badgeCategory;

    @Column(length = 20)
    private String badgeGrade;

    private Integer streakDayCount;

    @Builder
    public BomiBadge(
            Long id,
            Long memberId,
            String badgeCategory,
            String badgeGrade,
            Integer streakDayCount
    ) {
        this.id = id;
        this.memberId = memberId;
        this.badgeCategory = badgeCategory;
        this.badgeGrade = badgeGrade;
        this.streakDayCount = streakDayCount;
    }
}
