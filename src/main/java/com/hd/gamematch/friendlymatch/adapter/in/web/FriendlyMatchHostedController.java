package com.hd.gamematch.friendlymatch.adapter.in.web;

import com.hd.gamematch.friendlymatch.adapter.in.web.response.FindHostedMatchesResponse;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesQuery;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesUseCase;
import com.hd.gamematch.global.response.CommonResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/friendly-matches")
@RequiredArgsConstructor
public class FriendlyMatchHostedController {
    private final FindHostedMatchesUseCase findHostedMatchesUseCase;

    // 인증 여부와 무관하게 지정한 프로필의 주최 경기와 신청 집계를 조회한다.
    @GetMapping("/hosted")
    public ResponseEntity<CommonResponse<FindHostedMatchesResponse>> findHostedMatches(
            @RequestParam Long gameUserId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        // 기본값과 범위를 검증한 조건을 UseCase에 전달한다.
        var result = findHostedMatchesUseCase.findHostedMatches(FindHostedMatchesQuery.of(gameUserId, page, size));
        return ResponseEntity.ok(CommonResponse.success(FindHostedMatchesResponse.from(result)));
    }
}
