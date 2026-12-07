package com.hd.gamematch.friendlymatch.application.service;

import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesQuery;
import com.hd.gamematch.friendlymatch.application.port.in.hosted.FindHostedMatchesResult;
import com.hd.gamematch.friendlymatch.application.port.out.LoadHostedMatchesPort;
import com.hd.gamematch.friendlymatch.application.port.out.LoadHostedMatchRequestSummariesPort;
import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedMatchRow;
import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedRequestSummary;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchSort;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchState;
import com.hd.gamematch.game.domain.Game;
import com.hd.gamematch.gameuser.application.exception.GameUserNotFoundException;
import com.hd.gamematch.gameuser.application.port.in.find.FindGameUserQuery;
import com.hd.gamematch.gameuser.application.port.in.find.FindGameUserUseCase;
import com.hd.gamematch.gameuser.domain.GameUserProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;

// HTTP와 실제 SQL 대신 조회 조건 전달과 페이지 및 일괄 집계의 조합을 검증한다.
@ExtendWith(MockitoExtension.class)
class FindHostedMatchesServiceTest {
    private static final Long HOST_ID = 10L;
    private static final GameUserProfile HOST = new GameUserProfile(HOST_ID, "host",
            Game.of(1L, "League of Legends", "MOBA", null), 3L);
    private static final Instant UPDATED_AT = Instant.parse("2026-11-25T09:30:00Z");

    @Mock private FindGameUserUseCase findGameUserUseCase;
    @Mock private LoadHostedMatchesPort loadHostedMatchesPort;
    @Mock private LoadHostedMatchRequestSummariesPort loadHostedMatchRequestSummariesPort;
    @InjectMocks private FindHostedMatchesService service;

    // 존재 확인 뒤 페이지 경기의 신청 집계를 한 번에 조회한다.
    @Test
    void 주최_경기_페이지와_일괄_신청_집계를_조합한다() {
        // given: 목록 순서는 저장소가 정하며 집계의 Map 순서와는 무관하다.
        preparePage(12L, 3, 2, List.of(row(20L), row(10L)));
        given(loadHostedMatchRequestSummariesPort.loadSummaries(List.of(20L, 10L)))
                .willReturn(Map.of(10L, new HostedRequestSummary(1, 0, 1, null),
                        20L, new HostedRequestSummary(3, 2, 1, UPDATED_AT)));

        // when: 세 번째 페이지를 요청한다.
        FindHostedMatchesResult result = service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, 3, 2));

        // then: 전체 경기 수와 각 경기의 집계, 최신 시각을 그대로 조합한다.
        assertThat(result.totalCount()).isEqualTo(12L);
        assertThat(result.matches()).extracting(item -> item.matchId()).containsExactly(20L, 10L);
        assertThat(result.matches().get(0).activeRequestCount()).isEqualTo(3);
        assertThat(result.matches().get(0).pendingRequestCount()).isEqualTo(2);
        assertThat(result.matches().get(0).approvedRequestCount()).isEqualTo(1);
        assertThat(result.matches().get(0).latestRequestUpdatedAt()).isEqualTo(UPDATED_AT);
        var order = inOrder(findGameUserUseCase, loadHostedMatchesPort, loadHostedMatchRequestSummariesPort);
        order.verify(findGameUserUseCase).findGameUser(FindGameUserQuery.of(HOST_ID));
        order.verify(loadHostedMatchesPort).countByHostGameUserId(HOST_ID);
        order.verify(loadHostedMatchesPort).loadPage(HOST_ID, 3, 2);
        order.verify(loadHostedMatchRequestSummariesPort).loadSummaries(List.of(20L, 10L));
        then(loadHostedMatchRequestSummariesPort).shouldHaveNoMoreInteractions();
    }

    // 공개 조회이므로 프로필 소유자의 사용자 ID와 요청자 권한을 추가로 비교하지 않는다.
    @Test
    void 기본_조회_조건을_그대로_저장소에_전달한다() {
        preparePage(1L, 1, 20, List.of(row(20L)));
        given(loadHostedMatchRequestSummariesPort.loadSummaries(List.of(20L))).willReturn(Map.of());

        // when / then: 인증 사용자 정보 없이 조회할 수 있다.
        assertThat(service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, 1, 20)).matches()).hasSize(1);
        then(loadHostedMatchesPort).should().loadPage(HOST_ID, 1, 20);
    }

    // 없는 주최 프로필은 빈 목록과 구분하고 경기 조회 전에 종료한다.
    @Test
    void 게임_프로필이_없으면_경기와_집계를_조회하지_않는다() {
        given(findGameUserUseCase.findGameUser(FindGameUserQuery.of(HOST_ID)))
                .willThrow(new GameUserNotFoundException());

        // when / then: 기존 프로필 미존재 예외를 유지한다.
        assertThatThrownBy(() -> service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, 1, 20)))
                .isInstanceOf(GameUserNotFoundException.class);
        verifyNoInteractions(loadHostedMatchesPort, loadHostedMatchRequestSummariesPort);
    }

    // 주최 경기가 전혀 없으면 페이지와 신청 집계를 불필요하게 조회하지 않는다.
    @Test
    void 주최_경기가_없으면_전체_0건과_빈_페이지를_반환한다() {
        given(findGameUserUseCase.findGameUser(FindGameUserQuery.of(HOST_ID))).willReturn(HOST);
        given(loadHostedMatchesPort.countByHostGameUserId(HOST_ID)).willReturn(0L);

        // when / then: 전체 건수가 0이면 목록 조회도 생략한다.
        FindHostedMatchesResult result = service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, 1, 20));
        assertThat(result.totalCount()).isZero();
        assertThat(result.matches()).isEmpty();
        then(loadHostedMatchesPort).should().countByHostGameUserId(HOST_ID);
        then(loadHostedMatchesPort).shouldHaveNoMoreInteractions();
        verifyNoInteractions(loadHostedMatchRequestSummariesPort);
    }

    // 범위를 벗어난 페이지도 전체 경기 수는 유지한다.
    @Test
    void 빈_페이지는_전체_건수를_유지하고_신청_집계를_조회하지_않는다() {
        preparePage(12L, 9, 20, List.of());

        // when / then: 빈 페이지를 전체 0건으로 바꾸지 않는다.
        FindHostedMatchesResult result = service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, 9, 20));
        assertThat(result.totalCount()).isEqualTo(12L);
        assertThat(result.matches()).isEmpty();
        verifyNoInteractions(loadHostedMatchRequestSummariesPort);
    }

    // 신청이 없는 경기에는 집계 행이 없어도 목록 항목을 유지한다.
    @Test
    void 집계가_없는_경기는_세_건수를_0과_최근_시각_null로_반환한다() {
        preparePage(1L, 1, 20, List.of(row(20L)));
        given(loadHostedMatchRequestSummariesPort.loadSummaries(List.of(20L))).willReturn(Map.of());

        // when / then: 집계 누락을 경기 누락으로 해석하지 않는다.
        var item = service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, 1, 20)).matches().get(0);
        assertThat(item.activeRequestCount()).isZero();
        assertThat(item.pendingRequestCount()).isZero();
        assertThat(item.approvedRequestCount()).isZero();
        assertThat(item.latestRequestUpdatedAt()).isNull();
    }

    // 과거 시각을 모르는 집계 결과는 현재 시각으로 채우지 않는다.
    @Test
    void 신청_집계는_있지만_최근_시각을_모르면_null을_유지한다() {
        preparePage(1L, 1, 20, List.of(row(20L)));
        given(loadHostedMatchRequestSummariesPort.loadSummaries(List.of(20L)))
                .willReturn(Map.of(20L, new HostedRequestSummary(2, 1, 1, null)));

        // when / then: 건수와 시각의 알려짐 여부를 별개로 유지한다.
        var item = service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, 1, 20)).matches().get(0);
        assertThat(item.activeRequestCount()).isEqualTo(2);
        assertThat(item.latestRequestUpdatedAt()).isNull();
    }

    // 과거 경기와 모집 종료 상태를 Service에서 숨기거나 갱신하지 않는다.
    @Test
    void 과거의_모집_종료_경기도_저장소가_반환한_그대로_포함한다() {
        HostedMatchRow closed = new HostedMatchRow(30L, "Valorant", LocalDate.of(2020, 1, 1),
                LocalTime.of(18, 30), FriendlyMatchSort.INDIVIDUAL,
                FriendlyMatchState.RECRUITMENT_CLOSED, 8, "지난 경기");
        preparePage(1L, 1, 20, List.of(closed));
        given(loadHostedMatchRequestSummariesPort.loadSummaries(List.of(30L))).willReturn(Map.of());

        // when / then: 날짜, 상태와 개인전 전체 정원을 그대로 전달한다.
        var item = service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, 1, 20)).matches().get(0);
        assertThat(item.date()).isEqualTo(closed.date());
        assertThat(item.time()).isEqualTo(closed.time());
        assertThat(item.state()).isEqualTo(FriendlyMatchState.RECRUITMENT_CLOSED);
        assertThat(item.sort()).isEqualTo(FriendlyMatchSort.INDIVIDUAL);
        assertThat(item.capacity()).isEqualTo(8);
        assertThat(item.gameName()).isEqualTo("Valorant");
        assertThat(item.comment()).isEqualTo("지난 경기");
    }

    // 큰 페이지를 int 곱셈으로 offset 계산하다가 음수로 바꾸지 않는다.
    @Test
    void 큰_페이지_번호도_변형하지_않고_출력_포트에_전달한다() {
        preparePage(1L, Integer.MAX_VALUE, 20, List.of());

        // when / then: offset 계산은 페이지 저장소에서 long으로 처리할 계약이다.
        assertThat(service.findHostedMatches(FindHostedMatchesQuery.of(HOST_ID, Integer.MAX_VALUE, 20)).matches())
                .isEmpty();
        then(loadHostedMatchesPort).should().loadPage(HOST_ID, Integer.MAX_VALUE, 20);
        verifyNoInteractions(loadHostedMatchRequestSummariesPort);
    }

    // 프로필 존재와 전체 건수 및 현재 페이지를 공통으로 준비한다.
    private void preparePage(long totalCount, int page, int size, List<HostedMatchRow> rows) {
        given(findGameUserUseCase.findGameUser(FindGameUserQuery.of(HOST_ID))).willReturn(HOST);
        given(loadHostedMatchesPort.countByHostGameUserId(HOST_ID)).willReturn(totalCount);
        given(loadHostedMatchesPort.loadPage(HOST_ID, page, size)).willReturn(rows);
    }

    // 집계와 독립적으로 읽어 온 경기 목록 한 행을 만든다.
    private HostedMatchRow row(Long id) {
        return new HostedMatchRow(id, "League of Legends", LocalDate.of(2027, 6, 10),
                LocalTime.of(20, 0), FriendlyMatchSort.TEAM, FriendlyMatchState.RECRUITING, 5, "저녁 경기");
    }
}
