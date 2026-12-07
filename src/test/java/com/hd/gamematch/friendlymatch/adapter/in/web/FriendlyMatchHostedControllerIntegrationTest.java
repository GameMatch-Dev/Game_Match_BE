package com.hd.gamematch.friendlymatch.adapter.in.web;

import com.hd.gamematch.auth.adapter.out.persistence.UserJpaEntity;
import com.hd.gamematch.auth.adapter.out.persistence.UserJpaRepository;
import com.hd.gamematch.friendlymatch.adapter.out.persistence.FriendlyMatchJpaEntity;
import com.hd.gamematch.friendlymatch.adapter.out.persistence.FriendlyMatchJpaRepository;
import com.hd.gamematch.friendlymatch.adapter.out.persistence.MatchRequestJpaEntity;
import com.hd.gamematch.friendlymatch.adapter.out.persistence.MatchRequestJpaRepository;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatch;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchSort;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchState;
import com.hd.gamematch.friendlymatch.domain.MatchRequest;
import com.hd.gamematch.friendlymatch.domain.MatchRequestState;
import com.hd.gamematch.game.adapter.out.persistence.GameJpaEntity;
import com.hd.gamematch.game.adapter.out.persistence.GameJpaRepository;
import com.hd.gamematch.game.domain.Game;
import com.hd.gamematch.gameuser.adapter.out.persistence.GameUserJpaEntity;
import com.hd.gamematch.gameuser.adapter.out.persistence.GameUserJpaRepository;
import com.hd.gamematch.gameuser.domain.GameUserProfile;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 실제 보안과 HTTP 및 DB 연결을 검증한다. 독립 커밋과 동시 조회 및 성능 측정은 별도 검증이다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FriendlyMatchHostedControllerIntegrationTest {
    private static final LocalDate DATE = LocalDate.of(2027, 6, 10);
    private static final LocalTime TIME = LocalTime.of(20, 0);
    private static final Instant EARLY = Instant.parse("2026-11-25T08:00:00Z");
    private static final Instant LATE = Instant.parse("2026-11-25T10:00:00.123456Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private UserJpaRepository users;
    @Autowired private GameJpaRepository games;
    @Autowired private GameUserJpaRepository profiles;
    @Autowired private FriendlyMatchJpaRepository matches;
    @Autowired private MatchRequestJpaRepository requests;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    private Game game;
    private GameUserProfile host;
    private int profileSequence;

    // 실제 사용자와 프로필을 준비하며 사용자 ID와 프로필 ID의 혼동을 구분한다.
    @BeforeEach
    void 공개_목록의_주최_프로필을_준비한다() {
        GameJpaEntity saved = games.saveAndFlush(GameJpaEntity.of("League of Legends", "MOBA", null));
        game = Game.of(saved.getId(), saved.getName(), saved.getSort(), saved.getUrl());
        users.saveAndFlush(UserJpaEntity.create());
        host = profile();
        assertThat(host.id()).isNotEqualTo(host.userId());
    }

    // 토큰 없는 조회도 허용하며 기본 크기는 20이고 다른 주최자의 경기는 제외한다.
    @Test
    void 익명_조회는_기본_페이지_20건과_해당_프로필의_전체_건수를_반환한다() throws Exception {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 21; i++) ids.add(match(host, DATE, TIME, FriendlyMatchSort.TEAM,
                FriendlyMatchState.RECRUITING));
        match(profile(), DATE.plusDays(1), TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        flushAndClear();

        // when / then: 인증 사용자 없이 프로필 ID로 공개 요약만 조회한다.
        hosted("gameUserId=" + host.id())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.code").value("SUCCESS"))
                .andExpect(jsonPath("$.data.totalCount").value(21))
                .andExpect(jsonPath("$.data.matches.length()").value(20))
                .andExpect(jsonPath("$.data.matches[0].matchId").value(ids.get(20)))
                .andExpect(jsonPath("$.data.matches[19].matchId").value(ids.get(1)))
                .andExpect(jsonPath("$.data.matches[0].user").doesNotExist())
                .andExpect(jsonPath("$.data.matches[0].host").doesNotExist())
                .andExpect(jsonPath("$.data.matches[0].teamMemberIds").doesNotExist());
    }

    // 날짜와 시간 및 ID의 내림차순이 실제 두 번째 페이지에도 유지된다.
    @Test
    void 명시한_페이지는_날짜와_시간과_ID_순으로_잘라서_반환한다() throws Exception {
        Long oldest = match(host, DATE.minusDays(1), TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        Long earlierId = match(host, DATE, TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        Long laterId = match(host, DATE, TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        Long laterTime = match(host, DATE, TIME.plusHours(1), FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        Long laterDate = match(host, DATE.plusDays(1), TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        flushAndClear();

        hosted("gameUserId=" + host.id() + "&page=1&size=2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches[0].matchId").value(laterDate))
                .andExpect(jsonPath("$.data.matches[1].matchId").value(laterTime));
        hosted("gameUserId=" + host.id() + "&page=2&size=2")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(5))
                .andExpect(jsonPath("$.data.matches.length()").value(2))
                .andExpect(jsonPath("$.data.matches[0].matchId").value(laterId))
                .andExpect(jsonPath("$.data.matches[1].matchId").value(earlierId));
        hosted("gameUserId=" + host.id() + "&page=3&size=2")
                .andExpect(jsonPath("$.data.matches[0].matchId").value(oldest));
    }

    // 과거와 종료 경기도 제외하지 않고 두 모집 방식의 공개 코드를 반환한다.
    @ParameterizedTest
    @EnumSource(FriendlyMatchSort.class)
    void 과거의_종료_경기도_현재_목록_응답_형식으로_반환한다(FriendlyMatchSort sort) throws Exception {
        Long id = match(host, LocalDate.of(2020, 1, 1), TIME, sort, FriendlyMatchState.RECRUITMENT_CLOSED);
        flushAndClear();

        hosted("gameUserId=" + host.id()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches[0].matchId").value(id))
                .andExpect(jsonPath("$.data.matches[0].gameName").value("League of Legends"))
                .andExpect(jsonPath("$.data.matches[0].date").value("2020-01-01"))
                .andExpect(jsonPath("$.data.matches[0].time").value("20:00:00"))
                .andExpect(jsonPath("$.data.matches[0].sort").value(sort == FriendlyMatchSort.TEAM ? 0 : 1))
                .andExpect(jsonPath("$.data.matches[0].state").value(1))
                .andExpect(jsonPath("$.data.matches[0].capacity").value(5))
                .andExpect(jsonPath("$.data.matches[0].comment").value("공개 목록 검증"))
                .andExpect(jsonPath("$.data.matches[0].recruit").doesNotExist());
    }

    // 팀원 수를 신청 수로 세지 않고 모든 상태의 변경 시각을 UTC로 반환한다.
    @Test
    void 신청_네_상태의_건수와_거절_신청의_최신_UTC_시각을_반환한다() throws Exception {
        Long id = match(host, DATE, TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        request(id, MatchRequestState.PENDING, List.of(profile().id(), profile().id()), EARLY);
        request(id, MatchRequestState.APPROVED, List.of(), EARLY);
        request(id, MatchRequestState.CANCELLED, List.of(), EARLY);
        request(id, MatchRequestState.REJECTED, List.of(), LATE);
        flushAndClear();

        hosted("gameUserId=" + host.id()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches[0].activeRequestCount").value(2))
                .andExpect(jsonPath("$.data.matches[0].pendingRequestCount").value(1))
                .andExpect(jsonPath("$.data.matches[0].approvedRequestCount").value(1))
                .andExpect(jsonPath("$.data.matches[0].latestRequestUpdatedAt").value(LATE.toString()));
    }

    // 불명 시각이 섞인 목록 조회는 상태나 과거 시각을 자동으로 바꾸지 않는다.
    @Test
    void 불명_시각은_null이고_조회_후_신청과_경기_데이터가_유지된다() throws Exception {
        Long id = match(host, DATE, TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        Long unknown = request(id, MatchRequestState.APPROVED, List.of(), null);
        Long known = request(id, MatchRequestState.REJECTED, List.of(), LATE);
        flushAndClear();

        hosted("gameUserId=" + host.id()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches[0].latestRequestUpdatedAt").value((Object) null));
        flushAndClear();

        assertThat(matches.findById(id).orElseThrow().getState()).isEqualTo(FriendlyMatchState.RECRUITING);
        assertThat(requests.findById(unknown).orElseThrow().getState()).isEqualTo(MatchRequestState.APPROVED);
        assertThat(timestamp(unknown)).isNull();
        assertThat(timestamp(known)).isEqualTo(LocalDateTime.ofInstant(LATE, ZoneOffset.UTC));
    }

    // 신청 없는 경기는 집계 0과 null 시각을 반환한다.
    @Test
    void 신청이_없으면_집계는_0이고_최근_시각은_null이다() throws Exception {
        match(host, DATE, TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        flushAndClear();

        hosted("gameUserId=" + host.id()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches[0].activeRequestCount").value(0))
                .andExpect(jsonPath("$.data.matches[0].pendingRequestCount").value(0))
                .andExpect(jsonPath("$.data.matches[0].approvedRequestCount").value(0))
                .andExpect(jsonPath("$.data.matches[0].latestRequestUpdatedAt").value((Object) null));
    }

    // 프로필은 존재하지만 주최 경기 없이 빈 성공 응답을 받을 수 있다.
    @Test
    void 주최_경기가_없으면_빈_목록과_전체_0건을_반환한다() throws Exception {
        flushAndClear();
        hosted("gameUserId=" + host.id()).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(0))
                .andExpect(jsonPath("$.data.matches").isEmpty());
    }

    // 빈 페이지의 전체 수는 현재 페이지 크기와 구분한다.
    @Test
    void 마지막_페이지_밖이어도_실제_전체_건수를_유지한다() throws Exception {
        match(host, DATE, TIME, FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING);
        flushAndClear();
        hosted("gameUserId=" + host.id() + "&page=2&size=1").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.matches").isEmpty());
    }

    // 실제 프로필 조회에서 발생한 미존재 오류를 공통 실패 형식으로 변환한다.
    @Test
    void 없는_프로필은_404를_반환한다() throws Exception {
        hosted("gameUserId=" + Long.MAX_VALUE).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("GAME_USER_001"));
    }

    // 공개 경로의 잘못된 필수값과 타입 및 범위는 인증 오류 대신 입력 오류다.
    @ParameterizedTest
    @ValueSource(strings = {"", "gameUserId=wrong", "gameUserId=0", "gameUserId=1&page=0", "gameUserId=1&size=21"})
    void 잘못된_조회_조건은_400을_반환한다(String query) throws Exception {
        hosted(query).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_400"));
    }

    // 공개 목록 경로를 추가해도 생성 요청의 인증 요구는 유지한다.
    @Test
    void 경기_생성은_토큰_없이_요청하면_여전히_401이다() throws Exception {
        mockMvc.perform(post("/friendly-matches").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    // Authorization 헤더 없이 실제 공개 GET 요청을 보낸다.
    private ResultActions hosted(String query) throws Exception {
        return mockMvc.perform(get("/friendly-matches/hosted" + (query.isEmpty() ? "" : "?" + query))
                .accept(MediaType.APPLICATION_JSON));
    }

    // 프로필마다 실제 사용자를 만들어 공개 조회에 소유자 인증이 필요하지 않음을 검증한다.
    private GameUserProfile profile() {
        Long userId = users.saveAndFlush(UserJpaEntity.create()).getId();
        String nickname = "hostedHttp" + ++profileSequence;
        Long id = profiles.saveAndFlush(GameUserJpaEntity.of(userId, game.id(), nickname)).getId();
        return new GameUserProfile(id, nickname, game, userId);
    }

    // 목록의 필터와 정렬 및 응답 변환에 필요한 경기 행을 저장한다.
    private Long match(GameUserProfile owner, LocalDate date, LocalTime time,
                       FriendlyMatchSort sort, FriendlyMatchState state) {
        return matches.saveAndFlush(FriendlyMatchJpaEntity.from(new FriendlyMatch(null, owner, game,
                date, time, sort, state, 5, "공개 목록 검증"))).getId();
    }

    // 과거 시각 fixture는 UTC로 기록하고 unknown은 null로 남긴다.
    private Long request(Long matchId, MatchRequestState state, List<Long> members, Instant instant) {
        Long id = requests.saveAndFlush(MatchRequestJpaEntity.from(new MatchRequest(null, matchId,
                profile().id(), members, "집계 검증", state))).getId();
        jdbc.update("update match_request set updated_at=? where id=?",
                instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC), id);
        return id;
    }

    // 응답 이후 JDBC로 저장 시각을 다시 읽는다.
    private LocalDateTime timestamp(Long requestId) {
        return jdbc.queryForObject("select updated_at from match_request where id=?", LocalDateTime.class, requestId);
    }

    // SQL을 반영하고 1차 캐시를 비워 실제 DB 읽기를 준비한다.
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
