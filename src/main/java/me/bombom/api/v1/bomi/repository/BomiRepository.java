package me.bombom.api.v1.bomi.repository;

import me.bombom.api.v1.bomi.domain.Bomi;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BomiRepository extends JpaRepository<Bomi, Long>, CustomBomiRepository {
}
