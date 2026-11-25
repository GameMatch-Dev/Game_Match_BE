package com.hd.gamematch.friendlymatch.application.port.in.hosted;

import com.hd.gamematch.friendlymatch.domain.FriendlyMatchSort;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchState;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

// 경기 한 건의 공개 목록 정보와 신청 행 기준 집계를 전달한다.
public record HostedMatchSummary(
        Long matchId,
        String gameName,
        LocalDate date,
        LocalTime time,
        FriendlyMatchSort sort,
        FriendlyMatchState state,
        int capacity,
        String comment,
        long activeRequestCount,
        long pendingRequestCount,
        long approvedRequestCount,
        Instant latestRequestUpdatedAt
) {
}
