package com.hd.gamematch.friendlymatch.application.port.out;

import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedRequestSummary;

import java.util.List;
import java.util.Map;

// 현재 페이지의 경기 ID 전체에 해당하는 신청 집계를 한 번에 조회한다.
public interface LoadHostedMatchRequestSummariesPort {

    // 신청이 없는 경기는 Map에서 생략할 수 있으며 집계는 참가 인원이 아닌 신청 행 수다.
    Map<Long, HostedRequestSummary> loadSummaries(List<Long> matchIds);
}
