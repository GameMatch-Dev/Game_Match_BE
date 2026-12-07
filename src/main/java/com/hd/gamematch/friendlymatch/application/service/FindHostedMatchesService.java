package com.hd.gamematch.friendlymatch.application.service;

import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesQuery;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesResult;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesUseCase;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.HostedMatchSummary;
import com.hd.gamematch.friendlymatch.application.port.out.LoadHostedMatchesPort;
import com.hd.gamematch.friendlymatch.application.port.out.LoadHostedMatchRequestSummariesPort;
import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedMatchRow;
import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedRequestSummary;
import com.hd.gamematch.gameuser.application.port.in.find.FindGameUserQuery;
import com.hd.gamematch.gameuser.application.port.in.find.FindGameUserUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FindHostedMatchesService implements FindHostedMatchesUseCase {
    private final FindGameUserUseCase findGameUserUseCase;
    private final LoadHostedMatchesPort loadHostedMatchesPort;
    private final LoadHostedMatchRequestSummariesPort loadHostedMatchRequestSummariesPort;

    // 주최 프로필의 존재를 확인하고 현재 페이지와 신청 집계를 읽기 전용으로 조합한다.
    @Override
    public FindHostedMatchesResult findHostedMatches(FindHostedMatchesQuery query) {
        // 공개 조회이므로 소유자 권한은 검사하지 않고 없는 프로필만 기존 예외로 구분한다.
        findGameUserUseCase.findGameUser(FindGameUserQuery.of(query.gameUserId()));
        long totalCount = loadHostedMatchesPort.countByHostGameUserId(query.gameUserId());
        if (totalCount == 0) {
            return FindHostedMatchesResult.of(0, List.of());
        }

        // 빈 페이지도 실제 전체 건수를 유지하고 불필요한 집계 조회는 생략한다.
        List<HostedMatchRow> rows = loadHostedMatchesPort.loadPage(query.gameUserId(), query.page(), query.size());
        if (rows.isEmpty()) {
            return FindHostedMatchesResult.of(totalCount, List.of());
        }

        // 경기마다 집계하지 않고 현재 페이지의 ID 전체를 한 번에 전달한다.
        List<Long> matchIds = rows.stream().map(HostedMatchRow::matchId).toList();
        Map<Long, HostedRequestSummary> summaries = loadHostedMatchRequestSummariesPort.loadSummaries(matchIds);
        List<HostedMatchSummary> matches = rows.stream()
                .map(row -> combine(row, summaries.getOrDefault(row.matchId(), HostedRequestSummary.empty())))
                .toList();
        return FindHostedMatchesResult.of(totalCount, matches);
    }

    // 저장소의 목록 순서와 경기 상태 및 알 수 없는 변경 시각을 그대로 보존한다.
    private HostedMatchSummary combine(HostedMatchRow row, HostedRequestSummary summary) {
        return new HostedMatchSummary(row.matchId(), row.gameName(), row.date(), row.time(),
                row.sort(), row.state(), row.capacity(), row.comment(), summary.activeRequestCount(),
                summary.pendingRequestCount(), summary.approvedRequestCount(), summary.latestRequestUpdatedAt());
    }
}
