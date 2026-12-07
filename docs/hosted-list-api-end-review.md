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

### 2026-12-07 로그인 갱신 후 실제 리뷰

사용자 재개 요청으로 동일한 계약, src diff, 관련 소스와 기존 실행 증거를 다시 전달했다.
8401935 이후 제품 및 테스트 소스 변경은 없으며 과거494건 통과를 오늘 재실행한 것으로
표시하지 않는다. 호출 전 Codex 주간 잔여70%, 5시간96%, Claude 주간 UNAVAILABLE이었다.

helper 직접 호출은 인증 오류 없이 응답했으나 JSON findings 대신 계획 파일을 쓰겠다는
설명을 반환했다. exit0/is_error:false여도 유효 리뷰로 인정하지 않았다. 이후 같은 고정
템플릿 입력에 도구 없음, dontAsk, safe mode, 세션 미보존과 정적 리뷰 시스템 문구 및
JSON schema를 적용한 출력 형식 재시도를 한 번 실행했다. helper 소스는 수정하지 않았고
첫 응답의 지적이나 Codex 판정 근거를 재시도 입력에 추가하지 않았다.

| 호출 | 결과 | CLI 초 | wrapper 초 | CLI 보고 비용 USD |
| --- | --- | --- | --- | --- |
| helper 직접 | 형식 실패 | 190.929 | 193.2172469 | 0.5445696 |
| 같은 자료의 JSON 형식 재시도 | 유효 지적2건 | 240.543 | 242.5877318 | 0.5723060 |
| 합계 | 유효 리뷰1회 | 431.472 | 435.8049787 | 1.1168756 |

주 리뷰 모델은 claude-sonnet-5이며 CLI 총액에는 보조 Haiku 비용도 포함된다. 첫 호출의
input/cache 생성/cache 읽기/output은 2/76482/3293/18004 tokens, 두 번째는
2/74142/0/21779 tokens다. 이는 CLI 보고값이며 별도 청구서 확인이 아니다.
이전 인증 실패 비용은 모두0이다. 인증 호출이 성공했다는 사실로 결제 상태까지 단정하지 않는다.
원본은 claude-20261207-resume*, claude-20261207-structured*와 fixed-prompt.md에 보존했다.

### 지적 판정

| ID | Claude 등급 | Codex 판정 | 상태 |
| --- | --- | --- | --- |
| CR-1 | Medium | ACCEPT, P3 추가 쓰기 개선으로 범위 조정 | H2 재현과 최소 수정 및 전체 회귀 완료 |
| CR-2 | Low | REJECT, 이번 필수 수정 아님 | 기존 측정 분리 기록 확인 |

CR-1: MatchRequestPersistenceAdapter.java:60~69에서 bulk 재신청이 updated_at=t1을 기록하고
refresh한 뒤 entity.update(request)를 호출한다. MatchRequestJpaEntity.java:75는 t2를 다시
계산하므로 t1과 t2가 다르면 saveAndFlush에서 추가 scalar UPDATE가 생길 수 있다.
원래도 bulk→refresh→update 흐름은 있었지만 이번 시각 필드가 별도 dirty 변경을 만든다.
독립 Codex 리뷰어가 경로를 확인했다. 다만 실제 SQL 횟수는 재현하지 않았으므로
“항상 UPDATE2회”나 잠금 지연 증가를 실측 사실로 기록하지 않는다. 동일 트랜잭션의
조건부 선점과 저장 결과의 정확성은 유지되며 GET 성능 및 동일 승인 멱등성과도 별개다.

다음 단계는 MatchRequestTimestampIntegrationTest에 재신청 시 부모 행 UPDATE 수를
검증하는 재현 테스트를 먼저 작성하는 것이다. 수정 시 팀원 명단 교체와 경합 방어를
보존해야 하므로 Claude 제안의 saveAndFlush 단순 삭제를 그대로 적용하지 않는다.
이번 요청은 리뷰 재개 범위이므로 initial-code의 다음 구현 범위를 앞서 작성하지 않았다.

CR-2: 프로필 확인에 game/user 조회까지3회가 드는 것은 사실이며 후속 최적화 후보가
될 수 있다. 그러나 측정 기록은 이미 프로필 확인3회와 목록3회를 명시하고 원시SQL도
보존한다. 행마다 증가하는 N+1이나 잘못된 기준선은 아니다. exists 전용 경로 도입은
기존 연결 데이터 검증을 바꾸는 별도 선택이다. 이미 충족한 보고서 구분 제안을 새 결함이나
필수 수정으로 세지 않는다. 최종 두 판정도 구현과 분리된 Codex 리뷰어에게 확인했다.

### CR-1 후속 재현과 최소 수정 (2026-12-07)

사용자가 안내한 RED→최소 수정→회귀 흐름의 진행을 승인했다. 기존 initial-code 흐름에서
이번 명명된 CR-1 보완의 테스트와 최소 제품 코드는 AI가 직접 작성하는 예외로 진행했다.
테스트 작성, 제품 구현, 실제 회귀 실행과 독립 검토 담당을 분리했다.

MatchRequestTimestampIntegrationTest의 재신청 사례를 CANCELLED/REJECTED로 확장했다.
기존 JDBC 계측을 재사용해 준비 SQL을 제외하고 실제 부모 match_request UPDATE만 셌다.
팀원 테이블 변경은 제외하고, 새 소개·명단 교체·PENDING·UTC 시각과 식별자 보존은
UPDATE 수 검사 전에 확인했다. 초기 정규식이 Hibernate bulk 별칭을 놓쳐 잘못 GREEN이
됐으므로 선택적 별칭을 허용한 뒤 재실행했다. 최종 RED만 재현 증거로 사용한다.

- 명령: `gradlew.bat test --tests '*MatchRequestTimestampIntegrationTest' --console=plain`
- 최종 RED: 6건 중2건 실패, 오류/건너뜀0, exit1, Gradle24초.
- 두 상태 모두 `Expected size: 1 but was: 2`. 조건부 bulk UPDATE 뒤 scalar UPDATE가 실행됐다.
- 명단·소개·UTC 등 앞선 저장 결과 검증은 모두 통과했다.

제품 수정은 두 파일이다. MatchRequestJpaEntity에 replaceTeamMembers()를 분리하고,
MatchRequestPersistenceAdapter는 bulk 갱신→refresh 후 이 메서드로 팀원만 교체한다.
bulk에서 저장한 상태·소개·시각을 다시 변경하지 않는다. 조건부 갱신과 refresh 및
saveAndFlush는 유지해 기존 경합 방어와 팀원 변경 반영을 보존한다.

대상 GREEN은6건 모두 통과, 오류/건너뜀0, exit0, Gradle27초다. 두 재신청 사례의
부모 UPDATE1회를 확인했다. 이는 H2의 해당 경로에서 관측한 횟수 감소이며 처리량이나
잠금 지연 개선치를 측정한 결과는 아니다. RED 소스 해시 및 XML/로그와 GREEN XML/로그는
로컬 hosted-cr1-red* 및 hosted-cr1-green*로 보존했다.

별도 테스트 담당의 전체 회귀는47개 suite,495건, 실패/오류/건너뜀0, exit0, Gradle49초다.
기존 재신청 경합과 승인 동시성 및 독립 롤백도 포함한다. 이전494건에서 재신청 상태
매개변수 사례가 하나 늘었다. 구현과 분리된 독립 검토는 추가 수정 필요 결함이 없었다.
Claude 수정 후 재리뷰는 선택 사항으로 이번에는 실행하지 않았으며, 원래 지적 발견과
비용은 유지하고 수정 확인은 실행 테스트와 독립 Codex 검토의 증거로 구분했다.

## 남은 검증 경계

- MySQL 실행과 격리 수준, 실행 계획 및 대용량 성능은 검증하지 않았다.
- 비정상 데이터에서 연결 게임 행이 없으면 count와 INNER JOIN 목록이 달라질 수 있다.
  이는 정상 데이터 계약 밖의 정합성 경계이며, 현재 결함 재현으로 판정하지 않았다.
- H2 소규모 직렬 측정은 CTE 우위나 부하 한계 및 개선 효과의 근거가 아니다.
- Claude 읽기 전용 종료 리뷰와 판정, 채택한 CR-1의 H2 재현과 개선까지 완료했다.
  수정 후 Claude가 같은 소스를 다시 검토했다고 표시하지 않는다.
- 원격 PR과 CI 및 병합은 이번 보완 결과에 포함하지 않는다.
