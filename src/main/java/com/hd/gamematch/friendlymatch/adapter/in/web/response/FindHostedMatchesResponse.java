package com.hd.gamematch.friendlymatch.adapter.in.web.response;

import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesResult;

import java.util.List;

public record FindHostedMatchesResponse(long totalCount, List<HostedMatchSummaryResponse> matches) {

    // 업무 조회 결과를 전체 수와 목록을 가진 HTTP 응답으로 변환한다.
    public static FindHostedMatchesResponse from(FindHostedMatchesResult result) {
        return new FindHostedMatchesResponse(result.totalCount(), result.matches().stream()
                .map(HostedMatchSummaryResponse::from).toList());
    }
}
