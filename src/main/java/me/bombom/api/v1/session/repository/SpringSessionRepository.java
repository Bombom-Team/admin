package me.bombom.api.v1.session.repository;

import me.bombom.api.v1.session.domain.SpringSession;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface SpringSessionRepository extends JpaRepository<SpringSession, String> {

  @Modifying
  @Query(value = "DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME = :principalName", nativeQuery = true)
  void deleteByPrincipalName(@Param("principalName") String principalName);

  @Query(value = """
          SELECT COUNT(DISTINCT s.PRINCIPAL_NAME)
          FROM SPRING_SESSION s
          WHERE s.LAST_ACCESS_TIME >= :todayStartMillis
            AND s.EXPIRY_TIME > :nowMillis
            AND NOT EXISTS (
              SELECT 1
              FROM member m
              WHERE m.nickname = s.PRINCIPAL_NAME
                AND m.role_id = :excludedRoleId
            )
      """, nativeQuery = true)
  long countTodayActiveUsers(
      @Param("todayStartMillis") long todayStartMillis,
      @Param("nowMillis") long nowMillis,
      @Param("excludedRoleId") long excludedRoleId);
}
