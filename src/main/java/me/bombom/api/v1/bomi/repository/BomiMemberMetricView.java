package me.bombom.api.v1.bomi.repository;

public interface BomiMemberMetricView {

    Long getMemberId();

    String getNickname();

    String getEmail();

    Long getMedalCount();

    Long getGoldMedalCount();

    Long getSilverMedalCount();

    Long getBronzeMedalCount();

    Integer getBestStreakDays();

    Long getYearlyReadCount();

    Integer getOwnedFlag();
}
