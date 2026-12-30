package me.bombom.api.v1.bomi.repository;

import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiContinueReading;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BomiContinueReadingRepository extends JpaRepository<BomiContinueReading, Long> {

    @Query("SELECT c.memberId FROM BomiContinueReading c WHERE c.maxDayCount >= :threshold")
    List<Long> findMemberIdsWithMaxDayCountAtLeast(@Param("threshold") int threshold);
}
