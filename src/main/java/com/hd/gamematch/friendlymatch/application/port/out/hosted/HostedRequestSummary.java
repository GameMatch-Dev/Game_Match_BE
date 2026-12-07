package com.hd.gamematch.friendlymatch.application.port.out.hosted;

import java.time.Instant;

// 상태별 신청 행 수와 정확한 최근 변경 시각을 알 수 있을 때의 값을 전달한다.
public record HostedRequestSummary(
        long activeRequestCount,
        long pendingRequestCount,
        long approvedRequestCount,
        Instant latestRequestUpdatedAt
) {

    // 신청이 없는 경기의 집계를 표현하며 실제 과거 시각을 만들어 넣지 않는다.
    public static HostedRequestSummary empty() {
        return new HostedRequestSummary(0, 0, 0, null);
    }
}
