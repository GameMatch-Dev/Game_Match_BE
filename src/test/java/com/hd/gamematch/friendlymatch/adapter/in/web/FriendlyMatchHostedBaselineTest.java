package com.hd.gamematch.friendlymatch.adapter.in.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hd.gamematch.support.baseline.HostedBaselineConfiguration;
import com.hd.gamematch.support.baseline.JdbcRequestMetrics;
import com.hd.gamematch.support.baseline.JdbcRequestMetrics.RequestMetrics;
import com.hd.gamematch.support.baseline.JdbcRequestMetrics.SqlExecution;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// 로컬 H2와 실제 TCP HTTP의 현재 기준선을 기록한다. 운영 DB 성능이나 부하 한계를 주장하지 않는다.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:hosted_baseline;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
        "spring.datasource.password=", "server.address=127.0.0.1"})
@Import(HostedBaselineConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FriendlyMatchHostedBaselineTest {
    private static final int WARMUPS = 5;
    private static final int REPETITIONS = 30;
    private static final Instant LATEST = Instant.parse("2026-11-25T10:00:03.123456Z");
    private static final Path OUTPUT = Path.of("build", "reports", "hosted-baseline");
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private Environment environment;
    @Autowired private JdbcRequestMetrics metrics;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final List<Long> userIds = new ArrayList<>();
    private final List<Long> profileIds = new ArrayList<>();
    private final List<Long> matchIds = new ArrayList<>();
    private final List<Long> hostedIds = new ArrayList<>();
    private final List<Sample> samples = new ArrayList<>();
    private Long gameId;
    private Long hostId;
    private Long emptyHostId;

    private record Scenario(String name, long profileId, int page, int size, int status, long total, List<Long> ids) { }
    private record Sample(String scenario, int index, int status, long clientNs, RequestMetrics metrics) { }

    // 커밋된 fixture를 요청 스레드에서 읽고 워밍업을 제외한 모든 표본을 보존한다.
    @Test
    void 실제_HTTP의_SQL_횟수와_시간을_시나리오별로_측정한다() throws Exception {
        seedCommittedFixture();
        List<Long> ordered = new ArrayList<>(hostedIds);
        Collections.reverse(ordered);
        List<Scenario> scenarios = List.of(
                new Scenario("page-size-1", hostId, 1, 1, 200, 100, ordered.subList(0, 1)),
                new Scenario("page-size-20", hostId, 1, 20, 200, 100, ordered.subList(0, 20)),
                new Scenario("beyond-page", hostId, 1000, 20, 200, 100, List.of()),
                new Scenario("empty-host", emptyHostId, 1, 20, 200, 0, List.of()),
                new Scenario("missing-host", Long.MAX_VALUE, 1, 20, 404, 0, List.of()));
        for (Scenario scenario : scenarios) {
            for (int i = 0; i < WARMUPS; i++) call(scenario, -1);
            for (int i = 0; i < REPETITIONS; i++) samples.add(call(scenario, i));
        }
        // 크기가 20배가 되어도 실행 수가 늘지 않아야 목록별 추가 조회를 방지할 수 있다.
        assertThat(sqlCounts("page-size-20")).containsExactlyElementsOf(sqlCounts("page-size-1"));
        writeReports(scenarios);
    }

    // 준비 작업은 측정 필터 밖의 트랜잭션에서 완료하고 실제 HTTP를 시작하기 전에 커밋한다.
    private void seedCommittedFixture() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            userIds.add(insert("insert into users default values"));
            gameId = insert("insert into game(name,sort) values (?,?)", "Baseline Game", "MOBA");
            hostId = profile("baseline-host");
            emptyHostId = profile("baseline-empty");
            Long other = profile("baseline-other");
            List<Long> applicants = new ArrayList<>();
            for (int i = 0; i < 4; i++) applicants.add(profile("baseline-applicant-" + i));
            for (int i = 0; i < 100; i++) {
                Long id = insertMatch(hostId, LocalDate.of(2027, 6, 1).plusDays(i / 4), LocalTime.of(18 + (i % 4) / 2, 0));
                hostedIds.add(id);
                String[] states = {"PENDING", "APPROVED", "CANCELLED", "REJECTED"};
                for (int state = 0; state < states.length; state++) {
                    insert("insert into match_request(match_id,game_user_id,state,comment,updated_at) values (?,?,?,?,?)",
                            id, applicants.get(state), states[state], "baseline request",
                            Timestamp.valueOf(LocalDateTime.ofInstant(LATEST.minusSeconds(3 - state), ZoneOffset.UTC)));
                }
            }
            insertMatch(other, LocalDate.of(2030, 1, 1), LocalTime.NOON);
            assertThat(hostId).isNotEqualTo(userIds.get(1));
        });
    }

    private Long profile(String nickname) {
        Long userId = insert("insert into users default values");
        userIds.add(userId);
        Long id = insert("insert into game_user(user_id,game_id,nickname) values (?,?,?)", userId, gameId, nickname);
        profileIds.add(id);
        return id;
    }

    private Long insertMatch(Long owner, LocalDate date, LocalTime time) {
        Long id = insert("insert into friendly_match(host_game_user_id,game_id,match_date,match_time,sort,state,capacity,comment)"
                + " values (?,?,?,?,?,?,?,?)", owner, gameId, date, time, "TEAM", "RECRUITING", 5, "baseline match");
        matchIds.add(id);
        return id;
    }

    private Long insert(String sql, Object... values) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, new String[]{"id"});
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            return statement;
        }, keys);
        return keys.getKey().longValue();
    }

    // 응답 본문 수신까지의 시간과 서버 필터 및 JDBC 실행 시간을 각각 분리해서 기록한다.
    private Sample call(Scenario scenario, int index) throws Exception {
        String id = UUID.randomUUID().toString();
        URI uri = URI.create("http://127.0.0.1:" + environment.getRequiredProperty("local.server.port")
                + "/friendly-matches/hosted?gameUserId=" + scenario.profileId()
                + "&page=" + scenario.page() + "&size=" + scenario.size());
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(5))
                .header("X-Baseline-Id", id).header("Accept", "application/json").GET().build();
        long start = System.nanoTime();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long elapsed = System.nanoTime() - start;
        RequestMetrics result = metrics.take(id);
        assertThat(result).as("요청 %s의 계측 결과", scenario.name()).isNotNull();
        assertThat(response.statusCode()).isEqualTo(scenario.status());
        assertThat(result.sql()).isNotEmpty();
        assertThat(result.sql()).allSatisfy(sql -> assertThat(sql.template().toLowerCase()).startsWith("select "));
        JsonNode body = json.readTree(response.body());
        if (scenario.status() == 200) {
            assertThat(body.path("success").asBoolean()).isTrue();
            JsonNode data = body.path("data");
            assertThat(data.path("totalCount").asLong()).isEqualTo(scenario.total());
            assertThat(data.path("matches").size()).isEqualTo(scenario.ids().size());
            for (int i = 0; i < scenario.ids().size(); i++) {
                JsonNode match = data.path("matches").get(i);
                assertThat(match.path("matchId").asLong()).isEqualTo(scenario.ids().get(i));
                assertThat(match.path("activeRequestCount").asLong()).isEqualTo(2);
                assertThat(match.path("pendingRequestCount").asLong()).isEqualTo(1);
                assertThat(match.path("approvedRequestCount").asLong()).isEqualTo(1);
                assertThat(Instant.parse(match.path("latestRequestUpdatedAt").asText())).isEqualTo(LATEST);
            }
        } else {
            assertThat(body.path("success").asBoolean()).isFalse();
            assertThat(body.path("code").asText()).isEqualTo("GAME_USER_001");
        }
        return new Sample(scenario.name(), index, response.statusCode(), elapsed, result);
    }

    private List<Integer> sqlCounts(String scenario) {
        return samples.stream().filter(sample -> sample.scenario().equals(scenario))
                .map(sample -> sample.metrics().sql().size()).distinct().sorted().toList();
    }

    // 통계와 원시 표본 및 실제 실행 SQL을 남겨 후속 변경과 같은 조건으로 비교할 수 있게 한다.
    private void writeReports(List<Scenario> scenarios) throws Exception {
        Files.createDirectories(OUTPUT);
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("measuredAtUtc", Instant.now().toString());
        Process git = new ProcessBuilder("git", "rev-parse", "HEAD").redirectErrorStream(true).start();
        report.put("productHead", new String(git.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip());
        assertThat(git.waitFor()).isZero();
        report.put("java", System.getProperty("java.version"));
        report.put("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        report.put("database", jdbc.queryForObject("select h2version()", String.class));
        report.put("scope", "Local H2, loopback TCP HTTP, serial reused client; not MySQL, load or cold-start benchmark");
        report.put("fixture", Map.of("hostedMatches", 100, "otherHostMatches", 1, "requests", 400));
        report.put("warmupsPerScenario", WARMUPS);
        report.put("samplesPerScenario", REPETITIONS);
        report.put("timingDefinitions", Map.of("jdbcExecuteNs", "JDBC execute* duration only; excludes result consumption",
                "serverNs", "outer request filter through response serialization, before buffered response copy",
                "clientNs", "reused JDK HttpClient send through full response body receipt",
                "p95", "nearest-rank: sorted[ceil(0.95*n)-1]"));
        Map<String, Object> scenarioReports = new LinkedHashMap<>();
        StringBuilder csv = new StringBuilder("scenario,index,status,sqlCount,jdbcExecuteNs,serverNs,clientNs\n");
        StringBuilder traces = new StringBuilder();
        for (Scenario scenario : scenarios) {
            List<Sample> group = samples.stream().filter(sample -> sample.scenario().equals(scenario.name())).toList();
            Map<String, Object> entry = new LinkedHashMap<>();
            List<Integer> counts = sqlCounts(scenario.name());
            entry.put("sqlCounts", counts);
            entry.put("sqlMin", counts.get(0));
            entry.put("sqlMax", counts.get(counts.size() - 1));
            entry.put("status", scenario.status());
            entry.put("jdbcExecuteNs", distribution(group.stream().map(sample -> sample.metrics().jdbcExecuteNs()).toList()));
            entry.put("serverNs", distribution(group.stream().map(sample -> sample.metrics().serverNs()).toList()));
            entry.put("clientNs", distribution(group.stream().map(Sample::clientNs).toList()));
            scenarioReports.put(scenario.name(), entry);
            for (Sample sample : group) {
                csv.append(sample.scenario()).append(',').append(sample.index()).append(',').append(sample.status()).append(',')
                        .append(sample.metrics().sql().size()).append(',').append(sample.metrics().jdbcExecuteNs()).append(',')
                        .append(sample.metrics().serverNs()).append(',').append(sample.clientNs()).append('\n');
                traces.append(sample.scenario()).append(" sample=").append(sample.index()).append('\n');
                for (SqlExecution sql : sample.metrics().sql()) traces.append(sql.template()).append('\n');
            }
        }
        report.put("scenarios", scenarioReports);
        Files.writeString(OUTPUT.resolve("summary.json"), json.writerWithDefaultPrettyPrinter().writeValueAsString(report));
        Files.writeString(OUTPUT.resolve("samples.csv"), csv);
        Files.writeString(OUTPUT.resolve("traceSQL.txt"), traces);
        writeActualPlans();
    }

    private Map<String, Object> distribution(List<Long> values) {
        List<Long> sorted = values.stream().sorted().toList();
        int n = sorted.size();
        return Map.of("mean", values.stream().mapToLong(Long::longValue).average().orElseThrow(),
                "median", (sorted.get((n - 1) / 2) / 2.0 + sorted.get(n / 2) / 2.0),
                "p95", sorted.get((int) Math.ceil(0.95 * n) - 1), "n", n);
    }

    // 계측된 제품 SQL 중 JDBC 목록용 세 쿼리를 그대로 EXPLAIN하고 fixture 값만 바인딩한다.
    private void writeActualPlans() throws Exception {
        List<String> templates = samples.stream().filter(sample -> sample.scenario().equals("page-size-20"))
                .findFirst().orElseThrow().metrics().sql().stream().map(SqlExecution::template)
                .filter(sql -> sql.contains("from friendly_match") || sql.contains("from match_request")).toList();
        assertThat(templates).hasSize(3);
        StringBuilder plans = new StringBuilder("Actual H2 EXPLAIN only. Does not represent a MySQL execution plan.\n");
        List<Long> ordered = new ArrayList<>(hostedIds);
        Collections.reverse(ordered);
        for (String sql : templates) {
            Object[] parameters = sql.contains("from match_request") ? ordered.subList(0, 20).toArray()
                    : sql.contains("limit") ? new Object[]{hostId, 20, 0L} : new Object[]{hostId};
            String plan = jdbc.queryForObject("EXPLAIN " + sql, String.class, parameters);
            plans.append('\n').append(sql).append('\n').append(plan).append('\n');
        }
        Files.writeString(OUTPUT.resolve("plans.txt"), plans);
    }

    // 이 테스트가 생성한 행만 FK의 역순으로 지운다. 계측 대상 요청 밖에서 별도 커밋한다.
    @AfterEach
    void 생성한_fixture를_정리한다() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            NamedParameterJdbcTemplate named = new NamedParameterJdbcTemplate(jdbc);
            if (!matchIds.isEmpty()) {
                Map<String, Object> ids = Map.of("ids", matchIds);
                named.update("delete from match_request_member where request_id in (select id from match_request where match_id in (:ids))", ids);
                named.update("delete from friendly_match_participant where match_id in (:ids)", ids);
                named.update("delete from friendly_match_host_member where match_id in (:ids)", ids);
                named.update("delete from match_request where match_id in (:ids)", ids);
                named.update("delete from friendly_match where id in (:ids)", ids);
            }
            if (!profileIds.isEmpty()) named.update("delete from game_user where id in (:ids)", Map.of("ids", profileIds));
            if (gameId != null) jdbc.update("delete from game where id=?", gameId);
            if (!userIds.isEmpty()) named.update("delete from users where id in (:ids)", Map.of("ids", userIds));
        });
    }
}
