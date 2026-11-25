package com.hd.gamematch.friendlymatch.application.port.in.hosted;

// 특정 주최 프로필의 경기 목록 조회 범위를 전달한다.
public record FindHostedMatchesQuery(Long gameUserId, int page, int size) {

    public FindHostedMatchesQuery {
        if (gameUserId == null || gameUserId <= 0) {
            throw new IllegalArgumentException("gameUserId는 1 이상이어야 합니다.");
        }
        if (page < 1) {
            throw new IllegalArgumentException("page는 1 이상이어야 합니다.");
        }
        if (size < 1 || size > 20) {
            throw new IllegalArgumentException("size는 1 이상 20 이하여야 합니다.");
        }
    }

    // HTTP 입력을 검증된 조회 조건으로 묶는다.
    public static FindHostedMatchesQuery of(Long gameUserId, int page, int size) {
        return new FindHostedMatchesQuery(gameUserId, page, size);
    }
}
