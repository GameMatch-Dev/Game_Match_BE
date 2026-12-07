package com.hd.gamematch.friendlymatch.adapter.out.persistence;

import com.hd.gamematch.auth.adapter.out.persistence.UserJpaEntity;
import com.hd.gamematch.auth.adapter.out.persistence.UserJpaRepository;
import com.hd.gamematch.friendlymatch.application.port.in.approve.ApproveMatchRequestCommand;
import com.hd.gamematch.friendlymatch.application.port.in.approve.ApproveMatchRequestUseCase;
import com.hd.gamematch.friendlymatch.application.port.out.SaveMatchRequestPort;
import com.hd.gamematch.friendlymatch.domain.*;
import com.hd.gamematch.game.adapter.out.persistence.GameJpaEntity;
import com.hd.gamematch.game.adapter.out.persistence.GameJpaRepository;
import com.hd.gamematch.game.domain.Game;
import com.hd.gamematch.gameuser.adapter.out.persistence.GameUserJpaEntity;
import com.hd.gamematch.gameuser.adapter.out.persistence.GameUserJpaRepository;
import com.hd.gamematch.gameuser.domain.GameUserProfile;
import com.hd.gamematch.support.baseline.HostedBaselineConfiguration;
import com.hd.gamematch.support.baseline.JdbcRequestMetrics;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

// 실제 쓰기 경로의 시각 기록을 검증한다. 독립 커밋이나 시간별 성능 측정은 이 테스트의 범위가 아니다.
@SpringBootTest
@Import(HostedBaselineConfiguration.class)
@Transactional
class MatchRequestTimestampIntegrationTest {
    private static final LocalDateTime OLD = LocalDateTime.of(2020, 1, 1, 0, 0);
    @Autowired UserJpaRepository users;
    @Autowired GameJpaRepository games;
    @Autowired GameUserJpaRepository profiles;
    @Autowired FriendlyMatchJpaRepository matches;
    @Autowired MatchRequestJpaRepository requests;
    @Autowired SaveMatchRequestPort saveRequest;
    @Autowired ApproveMatchRequestUseCase approve;
    @Autowired EntityManager entityManager;
    @Autowired JdbcTemplate jdbc;
    @Autowired JdbcRequestMetrics metrics;
    private Long matchId;
    private Long requesterId;
    private Long hostUserId;

    // 실제 사용자와 프로필 및 승인 가능한 경기 데이터를 준비한다.
    @BeforeEach
    void 경기와_프로필을_준비한다() {
        GameJpaEntity savedGame = games.saveAndFlush(GameJpaEntity.of("game", "test", null));
        Game game = Game.of(savedGame.getId(), savedGame.getName(), savedGame.getSort(), null);
        hostUserId = users.saveAndFlush(UserJpaEntity.create()).getId();
        Long hostId = profiles.saveAndFlush(GameUserJpaEntity.of(hostUserId, game.id(), "host")).getId();
        Long requesterUserId = users.saveAndFlush(UserJpaEntity.create()).getId();
        requesterId = profiles.saveAndFlush(GameUserJpaEntity.of(requesterUserId, game.id(), "requester")).getId();
        FriendlyMatchJpaEntity match = FriendlyMatchJpaEntity.from(new FriendlyMatch(null,
                new GameUserProfile(hostId, "host", game, hostUserId), game,
                LocalDate.of(2027, 6, 10), LocalTime.of(20, 0), FriendlyMatchSort.TEAM,
                FriendlyMatchState.RECRUITING, 5, "timestamp test"));
        match.confirmHostRoster(List.of());
        matchId = matches.saveAndFlush(match).getId();
    }

    // 신규 신청은 실제 생성 순간의 UTC 시각을 기록한다.
    @Test
    void 신규_신청은_현재_UTC_변경_시각을_기록한다() {
        Instant before = Instant.now().minusSeconds(1);
        Long id = saveRequest.save(request(null, MatchRequestState.PENDING));
        assertRecent(id, before);
    }

    // 재신청은 소개와 명단 및 UTC 시각을 바꾸되 부모 신청 행은 한 번만 갱신한다.
    @ParameterizedTest
    @EnumSource(value = MatchRequestState.class, names = {"CANCELLED", "REJECTED"})
    void 재신청은_소개와_명단과_시각을_부모_UPDATE_한_번으로_갱신한다(MatchRequestState state) {
        Long gameId = matches.findById(matchId).orElseThrow().getGameId();
        Long oldMember = profiles.saveAndFlush(GameUserJpaEntity.of(
                users.saveAndFlush(UserJpaEntity.create()).getId(), gameId, "oldMember")).getId();
        Long newMember = profiles.saveAndFlush(GameUserJpaEntity.of(
                users.saveAndFlush(UserJpaEntity.create()).getId(), gameId, "newMember")).getId();
        Long id = requests.saveAndFlush(MatchRequestJpaEntity.from(new MatchRequest(
                null, matchId, requesterId, List.of(oldMember), "old comment", state))).getId();
        jdbc.update("update match_request set updated_at=? where id=?", OLD, id);
        // 준비 SQL과 영속성 컨텍스트의 영향을 제외한 뒤 실제 저장 SQL만 수집한다.
        flushAndClear();
        Instant before = Instant.now().minusSeconds(1);
        String measurementId = "reactivate-" + state;
        metrics.begin();
        try {
            saveRequest.save(new MatchRequest(id, matchId, requesterId,
                    List.of(newMember), "new comment", MatchRequestState.PENDING));
            entityManager.flush();
        } finally {
            metrics.finish(measurementId, 0L);
            metrics.clear();
        }
        JdbcRequestMetrics.RequestMetrics measured = metrics.take(measurementId);

        // 측정 종료 후 DB를 다시 읽어 기존 팀원의 제거와 새 신청 내용의 보존을 확인한다.
        assertRecent(id, before);
        MatchRequestJpaEntity saved = requests.findById(id).orElseThrow();
        assertThat(saved.getState()).isEqualTo(MatchRequestState.PENDING);
        assertThat(saved.getComment()).isEqualTo("new comment");
        assertThat(saved.getTeamMemberIds()).containsExactly(newMember);
        assertThat(saved.getMatchId()).isEqualTo(matchId);
        assertThat(saved.getGameUserId()).isEqualTo(requesterId);

        // 팀원 테이블의 변경은 제외하고 실제 부모 테이블 UPDATE 실행 횟수만 센다.
        List<String> parentUpdates = measured.sql().stream()
                .map(JdbcRequestMetrics.SqlExecution::template)
                .filter(sql -> sql.toLowerCase(Locale.ROOT)
                        .matches("^update\\s+match_request(?:\\s+\\w+)?\\s+set\\s+.*"))
                .toList();
        assertThat(parentUpdates).as("재신청의 match_request UPDATE SQL: %s", parentUpdates).hasSize(1);
    }

    // 최초 승인 상태 전이는 기존 신청 시각을 실제 승인 시각으로 바꾼다.
    @Test
    void 최초_승인은_변경_시각을_갱신한다() {
        Long id = storedRequest(MatchRequestState.PENDING, OLD);
        Instant before = Instant.now().minusSeconds(1);
        approve.approve(ApproveMatchRequestCommand.of(hostUserId, id));
        assertRecent(id, before);
    }

    // 저장을 하지 않는 동일 승인 재호출은 시각도 바꾸지 않는다.
    @Test
    void 동일_승인_재호출은_기록한_시각을_유지한다() {
        Long id = storedRequest(MatchRequestState.PENDING, OLD);
        approve.approve(ApproveMatchRequestCommand.of(hostUserId, id));
        flushAndClear();
        LocalDateTime first = timestamp(id);
        assertThat(first).isNotNull().isAfter(OLD);
        approve.approve(ApproveMatchRequestCommand.of(hostUserId, id));
        flushAndClear();
        assertThat(timestamp(id)).isEqualTo(first);
    }

    // 변경 이력이 없는 과거 행은 읽기만으로 현재 시각을 채우지 않는다.
    @Test
    void 모르는_과거_시각은_조회_후에도_null이다() {
        Long id = storedRequest(MatchRequestState.PENDING, null);
        requests.findById(id).orElseThrow().toDomain();
        flushAndClear();
        assertThat(timestamp(id)).isNull();
    }

    // DB 마이크로초 정밀도와 UTC 변환을 확인하고 실행 전후의 시간 범위를 비교한다.
    private void assertRecent(Long id, Instant before) {
        flushAndClear();
        LocalDateTime value = timestamp(id);
        assertThat(value).isNotNull();
        assertThat(value.toInstant(ZoneOffset.UTC)).isBetween(before, Instant.now().plusSeconds(1));
        assertThat(value.getNano() % 1_000).isZero();
    }

    // 과거 상태와 시각은 JDBC로 명시해 애플리케이션이 만든 현재 시각과 구분한다.
    private Long storedRequest(MatchRequestState state, LocalDateTime value) {
        Long id = requests.saveAndFlush(MatchRequestJpaEntity.from(request(null, state))).getId();
        jdbc.update("update match_request set updated_at=? where id=?", value, id);
        entityManager.clear();
        return id;
    }

    private MatchRequest request(Long id, MatchRequestState state) {
        return new MatchRequest(id, matchId, requesterId, List.of(), "updated comment", state);
    }

    private LocalDateTime timestamp(Long id) {
        return jdbc.queryForObject("select updated_at from match_request where id=?", LocalDateTime.class, id);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
