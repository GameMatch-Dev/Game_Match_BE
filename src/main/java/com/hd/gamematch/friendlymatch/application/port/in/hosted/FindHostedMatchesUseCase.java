package com.hd.gamematch.friendlymatch.application.port.in.hosted;

public interface FindHostedMatchesUseCase {

    // 주최 경기의 페이지와 신청 건수 집계를 조회한다.
    FindHostedMatchesResult findHostedMatches(FindHostedMatchesQuery query);
}
