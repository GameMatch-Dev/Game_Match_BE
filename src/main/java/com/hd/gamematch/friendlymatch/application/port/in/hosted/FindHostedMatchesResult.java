package com.hd.gamematch.friendlymatch.application.port.in.hosted;

import java.util.List;

// 전체 경기 수와 현재 페이지의 조회 결과를 전달한다.
public record FindHostedMatchesResult(long totalCount, List<HostedMatchSummary> matches) {

    public FindHostedMatchesResult {
        matches = List.copyOf(matches);
    }

    // 페이지가 비어 있어도 전체 경기 수는 유지한다.
    public static FindHostedMatchesResult of(long totalCount, List<HostedMatchSummary> matches) {
        return new FindHostedMatchesResult(totalCount, matches);
    }
}
