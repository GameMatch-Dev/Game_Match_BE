package com.hd.gamematch.friendlymatch.application.port.out.hosted;

import com.hd.gamematch.friendlymatch.domain.FriendlyMatchSort;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchState;

import java.time.LocalDate;
import java.time.LocalTime;

// 목록에 필요한 경기와 게임 이름을 전체 도메인 복원 없이 전달한다.
public record HostedMatchRow(
        Long matchId,
        String gameName,
        LocalDate date,
        LocalTime time,
        FriendlyMatchSort sort,
        FriendlyMatchState state,
        int capacity,
        String comment
) {
}
