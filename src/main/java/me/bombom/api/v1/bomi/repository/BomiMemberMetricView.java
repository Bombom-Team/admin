package me.bombom.api.v1.bomi.repository;

import java.time.LocalDateTime;

public interface BomiMemberMetricView {

    Long getMemberId();

    String getNickname();

    String getEmail();

    LocalDateTime getJoinedAt();

    Long getMedalCount();

    Long getGoldMedalCount();

    Long getSilverMedalCount();

    Long getBronzeMedalCount();

    Integer getBestStreakDays();

    Long getYearlyReadCount();

    Integer getOwnedFlag();
}
