package me.bombom.api.v1.bomi.repository;

import java.util.Collection;
import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiPose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BomiItemImageRepository extends JpaRepository<BomiItemImage, Long> {

    /**
     * 메서드 이름 쿼리는 zIndex 필드명을 해석하지 못해(ZIndex) JPQL로 정렬한다.
     */
    @Query("""
            SELECT i
            FROM BomiItemImage i
            WHERE i.pose = :pose
            ORDER BY i.zIndex
            """)
    List<BomiItemImage> findAllByPoseOrderedByZIndex(@Param("pose") BomiPose pose);

    List<BomiItemImage> findAllByItemId(Long itemId);

    List<BomiItemImage> findAllByImageUrlIn(Collection<String> imageUrls);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            DELETE FROM BomiItemImage i
            WHERE i.itemId = :itemId
            """)
    void deleteAllByItemId(@Param("itemId") Long itemId);
}
