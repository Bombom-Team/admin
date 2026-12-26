package me.bombom.api.v1.permission.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import me.bombom.api.v1.common.BaseEntity;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "admin_permission",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_admin_permission_member_permission",
                columnNames = {"member_id", "permission"}
        )
)
public class AdminPermission extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private AdminPermissionType permission;

    @Builder
    public AdminPermission(@NonNull Long memberId, @NonNull AdminPermissionType permission) {
        this.memberId = memberId;
        this.permission = permission;
    }

    public boolean isGrantedTo(Long memberId) {
        return this.memberId.equals(memberId);
    }
}
