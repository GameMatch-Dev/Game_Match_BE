package com.hd.gamematch.friendlymatch.application.port.out;

import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedMatchRow;

import java.util.List;

// 주최 경기의 전체 수와 정렬된 현재 페이지를 조회한다.
public interface LoadHostedMatchesPort {

    // 페이지 범위와 무관한 주최 프로필의 전체 경기 수를 반환한다.
    long countByHostGameUserId(Long gameUserId);

    // 날짜와 시간 및 ID 내림차순 페이지를 반환하며 offset은 long 범위로 계산한다.
    List<HostedMatchRow> loadPage(Long gameUserId, int page, int size);
}
