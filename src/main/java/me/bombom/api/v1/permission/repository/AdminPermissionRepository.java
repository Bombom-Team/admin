package me.bombom.api.v1.permission.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.domain.AdminPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminPermissionRepository extends JpaRepository<AdminPermission, Long> {

    List<AdminPermission> findAllByMemberIdOrderByPermission(Long memberId);

    List<AdminPermission> findAllByPermission(AdminPermissionType permission);

    boolean existsByMemberIdAndPermission(Long memberId, AdminPermissionType permission);

    // 부여/회수는 같은 권한의 보유자 행을 모두 잠근 뒤 판단해서, 동시에 서로를 회수해 보유자가 0명이 되는 상황을 막는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM AdminPermission p WHERE p.permission = :permission")
    List<AdminPermission> findAllByPermissionForUpdate(@Param("permission") AdminPermissionType permission);

    @Modifying
    @Query("DELETE FROM AdminPermission p WHERE p.memberId = :memberId")
    void deleteAllByMemberId(@Param("memberId") Long memberId);
}
