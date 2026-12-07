package com.hd.gamematch.friendlymatch.adapter.in.web;

import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesQuery;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesResult;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesUseCase;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.HostedMatchSummary;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchSort;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchState;
import com.hd.gamematch.gameuser.application.exception.GameUserNotFoundException;
import com.hd.gamematch.global.exception.GlobalExceptionHandler;
import com.hd.gamematch.support.security.SecuredWebMvcTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.oauth2.client.autoconfigure.servlet.OAuth2ClientWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = FriendlyMatchHostedController.class,
        excludeAutoConfiguration = OAuth2ClientWebSecurityAutoConfiguration.class)
@Import(GlobalExceptionHandler.class)
class FriendlyMatchHostedControllerWebMvcTest extends SecuredWebMvcTestSupport {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private FindHostedMatchesUseCase useCase;

    // 공개 조회는 토큰 없이 기본 페이지와 크기를 전달하고 집계 결과를 반환한다.
    @Test
    void 토큰_없이_기본_페이지로_주최_경기와_신청_건수를_조회한다() throws Exception {
        // given: 팀원이 여럿인 신청도 신청 건수로 반환하는 조회 결과를 준비한다.
        FindHostedMatchesQuery query = FindHostedMatchesQuery.of(10L, 1, 20);
        given(useCase.findHostedMatches(query)).willReturn(FindHostedMatchesResult.of(1,
                List.of(summary(FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITMENT_CLOSED,
                        Instant.parse("2026-11-25T09:30:00Z")))));

        // when / then: HTTP 경계의 기본값과 공개 응답 변환을 확인한다.
        mockMvc.perform(get("/friendly-matches/hosted").param("gameUserId", "10")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.matches[0].matchId").value(100))
                .andExpect(jsonPath("$.data.matches[0].gameName").value("League of Legends"))
                .andExpect(jsonPath("$.data.matches[0].date").value("2027-06-10"))
                .andExpect(jsonPath("$.data.matches[0].time").value("20:00:00"))
                .andExpect(jsonPath("$.data.matches[0].sort").value(0))
                .andExpect(jsonPath("$.data.matches[0].state").value(1))
                .andExpect(jsonPath("$.data.matches[0].capacity").value(5))
                .andExpect(jsonPath("$.data.matches[0].comment").value("저녁 경기"))
                .andExpect(jsonPath("$.data.matches[0].activeRequestCount").value(3))
                .andExpect(jsonPath("$.data.matches[0].pendingRequestCount").value(2))
                .andExpect(jsonPath("$.data.matches[0].approvedRequestCount").value(1))
                .andExpect(jsonPath("$.data.matches[0].latestRequestUpdatedAt").value("2026-11-25T09:30:00Z"))
                .andExpect(jsonPath("$.data.matches[0].recruit").doesNotExist())
                .andExpect(jsonPath("$.data.matches[0].user").doesNotExist());
        then(useCase).should().findHostedMatches(query);
    }

    // 명시한 페이지와 크기는 그대로 전달하고 빈 페이지에서도 전체 수를 유지한다.
    @Test
    void 명시한_페이지의_결과가_비어도_전체_경기_수를_유지한다() throws Exception {
        FindHostedMatchesQuery query = FindHostedMatchesQuery.of(10L, 3, 2);
        given(useCase.findHostedMatches(query)).willReturn(FindHostedMatchesResult.of(4, List.of()));
        mockMvc.perform(get("/friendly-matches/hosted").param("gameUserId", "10")
                        .param("page", "3").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(4))
                .andExpect(jsonPath("$.data.matches").isEmpty());
        then(useCase).should().findHostedMatches(query);
    }

    // 존재하는 프로필에 주최 경기가 없으면 오류 대신 빈 목록을 반환한다.
    @Test
    void 주최_경기가_없으면_200과_빈_목록이다() throws Exception {
        given(useCase.findHostedMatches(FindHostedMatchesQuery.of(10L, 1, 20)))
                .willReturn(FindHostedMatchesResult.of(0, List.of()));
        mockMvc.perform(get("/friendly-matches/hosted").param("gameUserId", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalCount").value(0))
                .andExpect(jsonPath("$.data.matches").isEmpty());
    }

    // 프로필 미존재는 UseCase가 판별하며 기존 프로필 오류 계약을 사용한다.
    @Test
    void 없는_프로필이면_404이다() throws Exception {
        given(useCase.findHostedMatches(FindHostedMatchesQuery.of(10L, 1, 20)))
                .willThrow(new GameUserNotFoundException());
        mockMvc.perform(get("/friendly-matches/hosted").param("gameUserId", "10"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("GAME_USER_001"));
    }

    // 공개 모집 방식과 상태 값은 enum 선언 순서에 의존하지 않는다.
    @ParameterizedTest
    @CsvSource({"TEAM,RECRUITING,0,0", "INDIVIDUAL,RECRUITMENT_CLOSED,1,1"})
    void 모집_방식과_상태를_명시한_숫자로_반환한다(FriendlyMatchSort sort,
            FriendlyMatchState state, int expectedSort, int expectedState) throws Exception {
        given(useCase.findHostedMatches(FindHostedMatchesQuery.of(10L, 1, 20)))
                .willReturn(FindHostedMatchesResult.of(1, List.of(summary(sort, state, null))));
        mockMvc.perform(get("/friendly-matches/hosted").param("gameUserId", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.matches[0].sort").value(expectedSort))
                .andExpect(jsonPath("$.data.matches[0].state").value(expectedState))
                .andExpect(jsonPath("$.data.matches[0].latestRequestUpdatedAt").value((Object) null));
    }

    // 필수 호스트 프로필을 생략하면 업무 조회 전에 거부한다.
    @Test
    void 프로필_ID를_생략하면_400이다() throws Exception {
        mockMvc.perform(get("/friendly-matches/hosted"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400"));
        verifyNoInteractions(useCase);
    }

    // 정수 형식과 양수 범위를 벗어난 프로필 ID를 거부한다.
    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc", "1.5", "9223372036854775808"})
    void 잘못된_프로필_ID면_400이다(String value) throws Exception {
        mockMvc.perform(get("/friendly-matches/hosted").param("gameUserId", value))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400"));
        verifyNoInteractions(useCase);
    }

    // 페이지는 양수 정수로만 받는다.
    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc", "1.5", "2147483648"})
    void 잘못된_페이지면_400이다(String value) throws Exception {
        mockMvc.perform(get("/friendly-matches/hosted").param("gameUserId", "10").param("page", value))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400"));
        verifyNoInteractions(useCase);
    }

    // 페이지 크기는 1부터 20까지의 정수만 허용한다.
    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "21", "abc", "1.5"})
    void 잘못된_크기면_400이다(String value) throws Exception {
        mockMvc.perform(get("/friendly-matches/hosted").param("gameUserId", "10").param("size", value))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON_400"));
        verifyNoInteractions(useCase);
    }

    // 이 값은 조회 결과의 HTTP 변환만 검증하며 정렬과 집계 SQL은 후속 테스트의 범위다.
    private HostedMatchSummary summary(FriendlyMatchSort sort, FriendlyMatchState state, Instant updatedAt) {
        return new HostedMatchSummary(100L, "League of Legends", LocalDate.of(2027, 6, 10),
                LocalTime.of(20, 0), sort, state, 5, "저녁 경기", 3, 2, 1, updatedAt);
    }
}
