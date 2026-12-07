package com.hd.gamematch.friendlymatch.adapter.out.persistence;

import com.hd.gamematch.friendlymatch.application.port.out.LoadHostedMatchRequestSummariesPort;
import com.hd.gamematch.friendlymatch.application.port.out.LoadHostedMatchesPort;
import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedMatchRow;
import com.hd.gamematch.friendlymatch.application.port.out.hosted.HostedRequestSummary;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchSort;
import com.hd.gamematch.friendlymatch.domain.FriendlyMatchState;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@Transactional(readOnly = true)
public class FriendlyMatchHostedPersistenceAdapter implements LoadHostedMatchesPort,
        LoadHostedMatchRequestSummariesPort {
    private final NamedParameterJdbcTemplate jdbc;

    public FriendlyMatchHostedPersistenceAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbcTemplate);
    }

    // 페이지 크기와 무관하게 주최 프로필의 전체 경기 수를 조회한다.
    @Override
    public long countByHostGameUserId(Long gameUserId) {
        return jdbc.queryForObject("select count(*) from friendly_match where host_game_user_id=:hostId",
                Map.of("hostId", gameUserId), Long.class);
    }

    // 필요한 게임 이름을 함께 읽고 큰 페이지도 long offset으로 처리한다.
    @Override
    public List<HostedMatchRow> loadPage(Long gameUserId, int page, int size) {
        long offset = ((long) page - 1) * size;
        return jdbc.query("""
                select m.id, g.name as game_name, m.match_date, m.match_time, m.sort, m.state, m.capacity, m.comment
                  from friendly_match m
                  join game g on g.id=m.game_id
                 where m.host_game_user_id=:hostId
                 order by m.match_date desc, m.match_time desc, m.id desc
                 limit :size offset :offset
                """, new MapSqlParameterSource("hostId", gameUserId).addValue("size", size).addValue("offset", offset),
                (row, index) -> new HostedMatchRow(row.getLong("id"), row.getString("game_name"),
                        row.getObject("match_date", LocalDate.class), row.getObject("match_time", LocalTime.class),
                        FriendlyMatchSort.valueOf(row.getString("sort")),
                        FriendlyMatchState.valueOf(row.getString("state")), row.getInt("capacity"), row.getString("comment")));
    }

    // 페이지 경기 전체를 한 번에 집계하고 모르는 시각이 섞이면 정확한 최댓값을 주장하지 않는다.
    @Override
    public Map<Long, HostedRequestSummary> loadSummaries(List<Long> matchIds) {
        if (matchIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, HostedRequestSummary> summaries = new LinkedHashMap<>();
        jdbc.query("""
                select match_id,
                       sum(case when state in ('PENDING','APPROVED') then 1 else 0 end) as active_count,
                       sum(case when state='PENDING' then 1 else 0 end) as pending_count,
                       sum(case when state='APPROVED' then 1 else 0 end) as approved_count,
                       case when count(updated_at)=count(*) then max(updated_at) else null end as latest_at
                  from match_request
                 where match_id in (:matchIds)
                 group by match_id
                """, Map.of("matchIds", matchIds), (row, index) -> {
            LocalDateTime latest = row.getObject("latest_at", LocalDateTime.class);
            summaries.put(row.getLong("match_id"), new HostedRequestSummary(row.getLong("active_count"),
                    row.getLong("pending_count"), row.getLong("approved_count"),
                    latest == null ? null : latest.toInstant(ZoneOffset.UTC)));
            return row.getLong("match_id");
        });
        return summaries;
    }
}
