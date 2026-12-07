# 주최 경기 목록 API 종료 검토

## 검토 기준

2026-11-26. 기준은 `819765751d66de90850a3c9baa269cca9ea2b414`부터
`840193564afc36be3f0f390724eed7f92b42d0bb`까지 35개 변경 파일이다.
요구사항은 [사용자 승인 계약](contracts/friendly-match-hosted-list.md)을 따른다.

Jira에서 `project = GM AND (text ~ "주최" OR text ~ "hosted")`를 검색했으나 일치 작업이
없었다. 연결된 Jira 키가 확인됐다고 주장하지 않는다. GitHub 연결 검색에서도 현재
브랜치의 PR은 없었다. Notion 원문 재조회는 인증 재시도 안내가 반복돼 확인하지 못했다.
이전 조회 출처와 이후 사용자 승인 변경을 기록한 계약을 이번 검토 기준으로 사용했다.

## 독립 검토와 실행 증거

구현 담당과 분리된 Codex 리뷰어가 공개 조회와 입력 검증, 날짜/시간/ID 정렬,
빈 페이지의 전체 건수, 숫자 상태 응답, 신청 행 집계, UTC 시각과 null 보존,
신규/재신청/최초 승인 시각 기록 및 GET 무변경과 보안 회귀를 검토했다.
현재 수정이 필요한 결함은 발견하지 못했다.

별도 테스트 담당의 실제 전체 실행은 `gradlew.bat test --console=plain`, 종료 코드0,
66초, 47개 suite와 494건 통과다. 실패/오류/건너뜀은 모두0이다. 리뷰어가 재실행한
결과로 표시하지 않는다. 이후 제품과 테스트 소스 변경은 없었다.

H2 실제 TCP 기준선은 목록1건/20건/범위밖/빈목록/없는프로필에서 SQL6/6/5/4/1회다.
150개 실측 요청의 SQL660개가 모두 SELECT였고, CSV의 통계를 별도 재계산했다.
수치와 경계는 [측정 기록](measurements/hosted-list-baseline.md)에 보존했다.

## Claude 교차 리뷰

요청된 외부 교차 리뷰를 위해 계약, 코드 diff, 선택한 관련 소스와 실행 증거를 준비했다.
전체 대화, Codex 독립 리뷰의 판단 근거와 비밀 설정은 전달 자료에 포함하지 않는다.

최초 실행 요청은 자동 승인 검토에서 이번 API의 구체적인 외부 전송 승인을 확인할 수
없다는 이유로 실행 전에 거절됐다. Claude 실행 및 외부 전송이 이뤄진 것으로 세지 않는다.
사용자가 이번 자료의 Anthropic 전송을 명시적으로 승인한 후 저장소 helper를 실행했다.
호출 전 Codex 주간 잔여84%, 5시간 잔여98%, Claude 주간 잔여 UNAVAILABLE이었다.
초기화나 크레딧은 사용하지 않았다.

helper는 프로세스 종료 코드1로 종료했다. Claude 결과는 `is_error:true`, `api_error_status:403`,
`terminal_reason:api_error`이며 다음 메시지를 반환했다.

> Your organization has disabled Claude subscription access for Claude Code

안내된 대안은 Anthropic API key 사용 또는 관리자의 구독 접근 활성화다. 기존 프로세스,
사용자 및 시스템 환경에 ANTHROPIC_API_KEY나 ANTHROPIC_AUTH_TOKEN은 설정되지 않았고,
확인한 Claude 설정에도 사용할 apiKeyHelper가 없었다. 비밀 값은 출력하거나 추가하지 않았다.
다른 인증으로 우회하거나 같은 요청을 반복 호출하지 않았다.

| 항목 | 실제 보고값 |
| --- | --- |
| 프로세스 종료 코드 | 1 |
| wrapper 시간 | 7.7389606초 |
| CLI 시간 / API 시간 | 2.018초 / 0초 |
| 비용 | $0 |
| input / cache 생성 / cache 읽기 / output tokens | 0 / 0 / 0 / 0 |
| 유효 리뷰 / 지적 판정 | 없음 / 수행 불가 |

JSON의 subtype은 success지만 is_error와 terminal_reason 및 403에 따라 실패로 판정했다.
결함0건이라는 리뷰 결과로 세지 않는다. 원본은 로컬 hosted-api-end-review 폴더의
claude-direct.json, claude-direct.log, claude-direct-meta.json에 보존했다.

### 사용자 요청 재시도

2026-11-26T12:57:58Z에 같은 helper와 같은 입력으로 한 번 재시도했다.
결과는 동일한 조직 구독 접근403, exit1이며 유효 리뷰는 없었다. CLI0.735초,
wrapper3.059599초, API0초, 비용$0, 모든 토큰0이다. 원본은
claude-retry1.json, claude-retry1.log, claude-retry1-meta.json으로 별도 보존했다.
두 호출의 총 보고 비용은 $0이며, 인증이 복구됐다고 판단하지 않는다.

### 2026-12-07 재시도

사용자의 재시도 지시로 동일 자료와 helper를 실행했다. 현재 HEAD2c38ea1과 리뷰 기준
8401935 사이 src 변경이 없음을 확인했다. 이번에는 이전403이 아닌 다음 오류로 종료했다.

> Failed to authenticate: OAuth session expired and could not be refreshed

exit1, CLI0.609초, wrapper3.3500355초, API0초, 비용$0, 모든 토큰0이다.
유효 리뷰는 없으며 이전 조직 접근 제한이 해결됐다고 단정할 수 없다. auth status의
loggedIn:true 및 pro 표시는 인증 갱신 성공이나 결제 확인의 근거로 사용하지 않는다.
로컬 `claude auth login`으로 재로그인한 뒤 재개해야 한다. 인증 설정은 변경하지 않았다.
원본은 claude-20261207.json/log 및 claude-20261207-meta.json으로 보존했다.

## 남은 검증 경계

- MySQL 실행과 격리 수준, 실행 계획 및 대용량 성능은 검증하지 않았다.
- 비정상 데이터에서 연결 게임 행이 없으면 count와 INNER JOIN 목록이 달라질 수 있다.
  이는 정상 데이터 계약 밖의 정합성 경계이며, 현재 결함 재현으로 판정하지 않았다.
- H2 소규모 직렬 측정은 CTE 우위나 부하 한계 및 개선 효과의 근거가 아니다.
- Claude 종료 리뷰는 계정 접근403으로 미완료다. 사용자가 로컬 API 인증을 설정하거나
  관리자가 구독 접근을 활성화한 후 같은 입력으로 재개할 수 있다.
- 제품과 테스트 소스는 변경하지 않았고 테스트를 불필요하게 재실행하지 않았다.
  원격 PR과 CI 및 병합도 이번 기록에 포함하지 않는다.
