package me.bombom.api.v1.bomi.repository;

import me.bombom.api.v1.bomi.domain.BomiMonthlyReading;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 지표 계산용 읽기 전용 테이블. admin 코드는 쓰지 않으며 테스트 데이터 준비에만 저장한다.
 */
public interface BomiMonthlyReadingRepository extends JpaRepository<BomiMonthlyReading, Long> {
}
