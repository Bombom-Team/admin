package me.bombom.api.v1.subscribe.repository;

import java.util.List;
import me.bombom.api.v1.subscribe.domain.Subscribe;
import me.bombom.api.v1.subscribe.domain.SubscribeStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubscribeRepository extends JpaRepository<Subscribe, Long> {

    List<Subscribe> findAllByMemberIdAndStatusOrderByCreatedAtDescIdDesc(Long memberId, SubscribeStatus status);
}
