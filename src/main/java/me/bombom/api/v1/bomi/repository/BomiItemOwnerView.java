package me.bombom.api.v1.bomi.repository;

import java.time.LocalDateTime;

public interface BomiItemOwnerView {

    Long getMemberId();

    String getNickname();

    String getEmail();

    LocalDateTime getGrantedAt();

    boolean getIsEquipped();
}
