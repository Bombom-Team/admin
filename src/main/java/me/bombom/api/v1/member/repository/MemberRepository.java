package me.bombom.api.v1.member.repository;

import me.bombom.api.v1.member.domain.Member;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MemberRepository extends JpaRepository<Member, Long>, CustomMemberRepository {

    boolean existsByIdAndRoleId(Long id, Long roleId);

    @Query("""
            SELECT COUNT(m) > 0
            FROM Member m
            JOIN Role r ON r.id = m.roleId
            WHERE m.id = :id AND r.authority = 'ADMIN'
            """)
    boolean existsAdminById(@Param("id") Long id);
}
