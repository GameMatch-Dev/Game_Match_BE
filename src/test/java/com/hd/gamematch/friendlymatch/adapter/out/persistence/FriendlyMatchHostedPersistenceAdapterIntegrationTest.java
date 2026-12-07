package com.hd.gamematch.friendlymatch.adapter.out.persistence;

import com.hd.gamematch.auth.adapter.out.persistence.UserJpaEntity;
import com.hd.gamematch.auth.adapter.out.persistence.UserJpaRepository;
import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedMatchRow;
import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedRequestSummary;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// 저장된 목록과 집계를 검증한다. 실제 쓰기 시각 기록과 SQL 성능 측정은 별도 검증이다.
@DataJpaTest
@Import(FriendlyMatchHostedPersistenceAdapter.class)
class FriendlyMatchHostedPersistenceAdapterIntegrationTest {
    private static final LocalDate DATE = LocalDate.of(2027, 6, 10);
    private static final LocalTime TIME = LocalTime.of(20, 0);
    private static final Instant EARLY = Instant.parse("2026-11-25T08:00:00Z");
    private static final Instant LATE = Instant.parse("2026-11-25T10:00:00Z");

    @Autowired private FriendlyMatchHostedPersistenceAdapter adapter;
    @Autowired private FriendlyMatchJpaRepository matches;
    @Autowired private MatchRequestJpaRepository requests;
    @Autowired private UserJpaRepository users;
    @Autowired private GameJpaRepository games;
    @Autowired private GameUserJpaRepository profiles;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private Game game;
    private GameUserProfile host;
    private int profileSequence;

    // 실제 사용자와 게임 프로필을 준비하고 사용자 ID와 프로필 ID를 구분한다.
    @BeforeEach
    void 주최_프로필을_준비한다() {
        GameJpaEntity saved = games.saveAndFlush(GameJpaEntity.of("League of Legends", "MOBA", null));
        game = Game.of(saved.getId(), saved.getName(), saved.getSort(), saved.getUrl());
        users.saveAndFlush(UserJpaEntity.create());
        host = profile();
        assertThat(host.userId()).isNotEqualTo(host.id());
        flushAndClear();
    }

    // 전체 건수는 사용자 ID가 아닌 주최 게임 프로필 ID로 제한한다.
    @Test
    void 다른_주최자의_경기를_전체_건수에_포함하지_않는다() {
        // given: 주최 경기 두 건과 다른 프로필의 경기 한 건을 저장한다.
        match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        match(host, DATE, TIME, FriendlyMatchState.RECRUITMENT_CLOSED);
        GameUserProfile other = profile();
        match(other, DATE, TIME, FriendlyMatchState.RECRUITING);
        flushAndClear();

        // when / then: 프로필별 전체 수와 없는 주최 프로필의 빈 결과를 구분한다.
        assertThat(adapter.countByHostGameUserId(host.id())).isEqualTo(2);
        assertThat(adapter.countByHostGameUserId(other.id())).isEqualTo(1);
        assertThat(adapter.countByHostGameUserId(Long.MAX_VALUE)).isZero();
    }

    // 날짜와 시간 및 ID의 내림차순을 사용하며 과거와 종료 경기도 제외하지 않는다.
    @Test
    void 과거와_종료_경기를_포함해_날짜_시간_ID_내림차순으로_복원한다() {
        // given: 같은 날짜와 시간의 경기까지 포함해 정렬 기준을 모두 구분한다.
        Long past = match(host, LocalDate.of(2020, 1, 1), TIME, FriendlyMatchState.RECRUITING);
        Long earlierTime = match(host, DATE, LocalTime.of(19, 0), FriendlyMatchState.RECRUITING);
        Long tiedFirst = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        Long tiedLast = match(host, DATE, TIME, FriendlyMatchState.RECRUITMENT_CLOSED);
        match(profile(), DATE.plusDays(1), TIME, FriendlyMatchState.RECRUITING);
        flushAndClear();

        // when: 페이지에서 실제 경기와 게임 이름을 함께 복원한다.
        List<HostedMatchRow> rows = adapter.loadPage(host.id(), 1, 20);

        // then: 다른 주최자는 제외하고 동률은 큰 ID부터 반환한다.
        assertThat(rows).extracting(HostedMatchRow::matchId)
                .containsExactly(tiedLast, tiedFirst, earlierTime, past);
        assertThat(rows.get(0)).isEqualTo(new HostedMatchRow(tiedLast, game.name(), DATE, TIME,
                FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITMENT_CLOSED, 5, "목록 검증"));
    }

    // 페이지 번호는 1부터 시작하고 범위 밖의 페이지에서도 전체 수는 유지한다.
    @Test
    void 페이지별_범위와_빈_페이지를_조회한다() {
        Long first = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        Long second = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        Long third = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        flushAndClear();

        assertThat(adapter.loadPage(host.id(), 1, 2)).extracting(HostedMatchRow::matchId)
                .containsExactly(third, second);
        assertThat(adapter.loadPage(host.id(), 2, 2)).extracting(HostedMatchRow::matchId).containsExactly(first);
        assertThat(adapter.loadPage(host.id(), 3, 2)).isEmpty();
        assertThat(adapter.countByHostGameUserId(host.id())).isEqualTo(3);
    }

    // 큰 페이지의 offset을 int로 곱해 음수나 작은 값으로 넘치지 않도록 한다.
    @Test
    void 최대_페이지_번호도_offset_넘침_없이_빈_페이지를_반환한다() {
        match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        flushAndClear();

        assertThat(adapter.loadPage(host.id(), Integer.MAX_VALUE, 20)).isEmpty();
        assertThat(adapter.countByHostGameUserId(host.id())).isEqualTo(1);
    }

    // 빈 경기 ID 목록은 빈 집계 결과로 처리한다.
    @Test
    void 집계할_경기_ID가_없으면_빈_Map을_반환한다() {
        assertThat(adapter.loadSummaries(List.of())).isEmpty();
    }

    // 집계는 팀원 수가 아닌 신청 행 수이며 취소와 거절은 active에서 제외한다.
    @Test
    void 네_신청_상태를_신청_건수로_집계한다() {
        Long id = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        request(id, MatchRequestState.PENDING, List.of(profile().id(), profile().id()), EARLY);
        request(id, MatchRequestState.APPROVED, List.of(profile().id()), EARLY);
        request(id, MatchRequestState.CANCELLED, List.of(), EARLY);
        request(id, MatchRequestState.REJECTED, List.of(), EARLY);
        flushAndClear();

        assertThat(adapter.loadSummaries(List.of(id)).get(id))
                .isEqualTo(new HostedRequestSummary(2, 1, 1, EARLY));
    }

    // 여러 경기의 집계를 분리하며 요청한 경기 ID에 해당하는 결과만 반환한다.
    @Test
    void 페이지_경기_ID_전체를_집계하되_다른_경기는_포함하지_않는다() {
        Long first = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        Long second = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        Long outside = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        request(first, MatchRequestState.PENDING, List.of(), EARLY);
        request(second, MatchRequestState.APPROVED, List.of(), LATE);
        request(outside, MatchRequestState.PENDING, List.of(), LATE);
        flushAndClear();

        Map<Long, HostedRequestSummary> result = adapter.loadSummaries(List.of(second, first));
        assertThat(result).containsOnlyKeys(first, second);
        assertThat(result.get(first)).isEqualTo(new HostedRequestSummary(1, 1, 0, EARLY));
        assertThat(result.get(second)).isEqualTo(new HostedRequestSummary(1, 0, 1, LATE));
    }

    // 신청 없는 경기는 Map에서 생략하거나 명시적인 0과 null로 반환할 수 있다.
    @Test
    void 신청이_없는_경기의_집계는_0과_null로_해석된다() {
        Long id = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        flushAndClear();

        HostedRequestSummary summary = adapter.loadSummaries(List.of(id))
                .getOrDefault(id, HostedRequestSummary.empty());
        assertThat(summary).isEqualTo(new HostedRequestSummary(0, 0, 0, null));
    }

    // 최종 변경 시각은 active뿐 아니라 취소와 거절을 포함한 전체 신청에서 찾는다.
    @Test
    void 모든_시각이_알려지면_거절_신청의_최신_시각도_반환한다() {
        Long id = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        request(id, MatchRequestState.PENDING, List.of(), EARLY);
        request(id, MatchRequestState.REJECTED, List.of(), LATE);
        flushAndClear();

        assertThat(adapter.loadSummaries(List.of(id)).get(id))
                .isEqualTo(new HostedRequestSummary(1, 1, 0, LATE));
    }

    // 알려진 시각이 있어도 모르는 신청 하나가 있으면 정확한 전체 최댓값을 주장하지 않는다.
    @Test
    void 변경_시각을_모르는_신청이_섞이면_최근_변경_시각은_null이다() {
        Long id = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        request(id, MatchRequestState.APPROVED, List.of(), LATE);
        request(id, MatchRequestState.CANCELLED, List.of(), null);
        flushAndClear();

        assertThat(adapter.loadSummaries(List.of(id)).get(id))
                .isEqualTo(new HostedRequestSummary(1, 0, 1, null));
    }

    // 모르는 과거 시각을 현재 시각으로 만들어 채우지 않는다.
    @Test
    void 모든_신청의_변경_시각이_없으면_null을_유지한다() {
        Long id = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        request(id, MatchRequestState.PENDING, List.of(), null);
        flushAndClear();

        assertThat(adapter.loadSummaries(List.of(id)).get(id))
                .isEqualTo(new HostedRequestSummary(1, 1, 0, null));
    }

    // 목록과 집계 조회는 경기 상태와 신청 시각을 자동으로 변경하지 않는다.
    @Test
    void 목록과_집계_조회는_모집_상태와_신청_시각을_바꾸지_않는다() {
        Long id = match(host, DATE, TIME, FriendlyMatchState.RECRUITING);
        Long requestId = request(id, MatchRequestState.APPROVED, List.of(), null);
        flushAndClear();

        adapter.loadPage(host.id(), 1, 20);
        adapter.loadSummaries(List.of(id));
        flushAndClear();

        assertThat(matches.findById(id).orElseThrow().getState()).isEqualTo(FriendlyMatchState.RECRUITING);
        assertThat(jdbc.queryForObject("select updated_at from match_request where id=?",
                LocalDateTime.class, requestId)).isNull();
        assertThat(requests.findById(requestId).orElseThrow().getState()).isEqualTo(MatchRequestState.APPROVED);
    }

    // 모든 신청자와 주최자를 실제 사용자 소유의 게임 프로필로 준비한다.
    private GameUserProfile profile() {
        Long userId = users.saveAndFlush(UserJpaEntity.create()).getId();
        String nickname = "fixture" + ++profileSequence;
        Long profileId = profiles.saveAndFlush(GameUserJpaEntity.of(userId, game.id(), nickname)).getId();
        return new GameUserProfile(profileId, nickname, game, userId);
    }

    // 현재 날짜를 기준으로 필터링하지 않도록 날짜와 상태를 명시해 저장한다.
    private Long match(GameUserProfile owner, LocalDate date, LocalTime time, FriendlyMatchState state) {
        return matches.saveAndFlush(FriendlyMatchJpaEntity.from(new FriendlyMatch(
                null, owner, game, date, time, FriendlyMatchSort.TEAM, state, 5, "목록 검증"))).getId();
    }

    // updated_at은 후속 마이그레이션에서 추가할 내부 컬럼이며 이 테스트에서 스키마를 만들지 않는다.
    private Long request(Long matchId, MatchRequestState state, List<Long> memberIds, Instant updatedAt) {
        Long requestId = requests.saveAndFlush(MatchRequestJpaEntity.from(new MatchRequest(
                null, matchId, profile().id(), memberIds, "집계 검증", state))).getId();
        // 시간대 없는 컬럼의 UTC 저장 규칙을 명시하고 모르는 과거 시각도 직접 준비한다.
        jdbc.update("update match_request set updated_at=? where id=?",
                updatedAt == null ? null : LocalDateTime.ofInstant(updatedAt, ZoneOffset.UTC), requestId);
        return requestId;
    }

    // SQL 반영 후 캐시를 비워 실제 저장 결과를 읽도록 한다.
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
