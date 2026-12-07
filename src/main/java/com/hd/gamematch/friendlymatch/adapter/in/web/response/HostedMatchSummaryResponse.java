package com.hd.gamematch.friendlymatch.adapter.in.web.response;

import com.hd.gamematch.friendlymatch.application.port.in.hosted.HostedMatchSummary;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record HostedMatchSummaryResponse(
        Long matchId,
        String gameName,
        LocalDate date,
        LocalTime time,
        int sort,
        int state,
        int capacity,
        String comment,
        long activeRequestCount,
        long pendingRequestCount,
        long approvedRequestCount,
        Instant latestRequestUpdatedAt
) {

    // 목록의 공개 숫자 코드는 enum 순서 대신 계약에 따라 명시적으로 변환한다.
    public static HostedMatchSummaryResponse from(HostedMatchSummary summary) {
        return new HostedMatchSummaryResponse(
                summary.matchId(), summary.gameName(), summary.date(), summary.time(),
                switch (summary.sort()) {
                    case TEAM -> 0;
                    case INDIVIDUAL -> 1;
                },
                switch (summary.state()) {
                    case RECRUITING -> 0;
                    case RECRUITMENT_CLOSED -> 1;
                },
                summary.capacity(), summary.comment(), summary.activeRequestCount(),
                summary.pendingRequestCount(), summary.approvedRequestCount(), summary.latestRequestUpdatedAt());
    }
}
