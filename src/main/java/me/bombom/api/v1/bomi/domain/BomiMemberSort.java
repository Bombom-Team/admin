package me.bombom.api.v1.bomi.domain;

/**
 * 봄이 아이템 부여 대상을 고를 때 회원 목록을 정렬하는 지표. 가입일(JOINED_AT)만 오래된 순이고 나머지는 내림차순이다.
 */
public enum BomiMemberSort {

    MEDAL_COUNT,
    BEST_STREAK,
    YEARLY_READ_COUNT,
    JOINED_AT
}
