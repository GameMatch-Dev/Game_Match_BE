# 주최 경기 목록과 신청 집계 계약

2026-11-25. 사용자 진행 지시로 세 정책 묶음을 확정했다.
기존 Notion 문서는 [주최 경기 목록](https://app.notion.com/117b13d8d4418291aeb1016e176f996e)이며
이번 준비 단계에서 원문을 다시 조회했다. Jira 검색에서는 연결할 작업을 찾지 못했다.

## 요청과 조회 범위

- `GET /friendly-matches/hosted`는 공개 조회다. JWT 없이 타인의 게임 프로필 ID도 조회할 수 있다.
- `gameUserId`는 양수 정수 필수다. 없는 프로필은 기존 `404 GAME_USER_001`이다.
- `page`는 기본1이며 1 이상, `size`는 기본20이며 1~20이다.
- 누락된 필수값과 잘못된 타입 및 범위는 `400 COMMON_400`이다.
- 과거 경기와 모집 종료 경기를 포함한다. 경기 날짜 DESC, 시간 DESC, 경기 ID DESC로 정렬한다.
- 프로필에 주최 경기가 없으면 200과 빈 목록이다. 범위를 벗어난 빈 페이지에서도
  해당 주최 프로필의 전체 경기 수를 유지한다.
- 응답은 공통 성공 형식이며 data는 `{totalCount, matches}`다.
  이는 구형 Notion의 data 배열에 페이지 정보를 추가한 새 계약이다.

## 목록 항목

각 항목은 matchId, gameName, date, time, sort, state, capacity, comment,
activeRequestCount, pendingRequestCount, approvedRequestCount와 latestRequestUpdatedAt을 가진다.

- 구형 `recruit` 대신 현재 제품의 `capacity`를 사용한다.
- TEAM의 capacity는 각 팀 최대 인원, INDIVIDUAL은 경기 전체 실제 참가자의 최대 인원이다.
- sort는 TEAM=0, INDIVIDUAL=1이다.
- 목록의 state는 RECRUITING=0, RECRUITMENT_CLOSED=1로 명시적으로 매핑한다.
  enum 순서에 의존하지 않는다. 기존 생성 응답의 종료 상태 처리 변경은 이 계약의 범위가 아니다.
- 집계는 참가 인원수가 아닌 신청 행 수다. 대표와 팀원이 함께 신청해도 신청은1건이다.
- pendingRequestCount는 PENDING, approvedRequestCount는 APPROVED,
  activeRequestCount는 PENDING+APPROVED다. CANCELLED와 REJECTED는 active에서 제외한다.
- 신청이 없으면 집계는 모두0이다. 신청자 명단이나 사용자 개인정보는 추가하지 않는다.

## 신청 변경 시각

- 신규 신청, 성공한 재신청과 최초 승인 시 실제 변경 시각을 기록한다.
- 저장이 없는 동일 승인 재호출은 변경 시각을 갱신하지 않는다.
- 모든 신청 상태를 포함한 최종 변경 시각의 최댓값을 UTC ISO-8601의 Z 문자열로 반환한다.
  경기 date/time의 기존 의미는 변경하지 않는다.
- 과거 변경 시각이 없는 행에 현재 시각을 임의로 채우지 않는다.
- 신청이 없거나 변경 시각이 불명인 신청이 하나라도 있으면 latestRequestUpdatedAt은 null이다.
  모든 시각이 알려진 경우에만 정확한 전체 최댓값을 반환한다.
- 재신청 bulk JPQL은 Entity callback을 우회하므로 실제 구현에서 시각을 별도로 반영해야 한다.
- GET은 읽기 전용이며 경기 상태나 변경 시각을 갱신하지 않는다.

## 학습 흐름과 검증 경계

사용자는 이전과 같은 initial-code의 단계별 RED/GREEN 흐름을 유지하면서 이번 Controller
테스트와 그 RED를 해결하는 구현 파일은 AI가 직접 작성하도록 승인했다.
이번 Controller 단계의 실행, 독립 검토, 파일별 커밋과 로드맵 갱신을 묶어서 진행한다.
이는 후속 Service와 Persistence 또는 다른 API의 포괄적인 구현 승인이 아니다.

Controller → Service → Persistence → 실제 HTTP 통합 순서로 진행한다.
정상 페이지 조회와 필요한 정보 및 신청 집계를 일괄 조회하는 기준선부터 구현한다.
일부러 N+1을 만들어 개선 폭을 키우지 않는다. 실제 SQL 수와 실행 계획 및 HTTP 시간을
측정한 뒤 CTE/Projection 등의 대안을 같은 결과와 정렬 및 페이지 조건으로 비교한다.

과거 121→81→1은 별도 레거시 재구성 실험이며 과거 실제 hosted 경로101회와도 다르다.
둘 다 이번 신규 제품의 측정 결과로 사용하지 않는다. 취소와 거절 API를 먼저 만들 필요는
없으며 네 상태 집계는 테스트 데이터로 검증한다. Claude 리뷰는 API 종료 시 수행한다.

## Service 단계 진행 승인

사용자는 이후 목록 Service 단계 전체의 AI 직접 작성을 승인했다.
테스트 작성과 실제 RED 확인, 필요한 출력 Port 및 조회 모델과 Service 구현,
GREEN과 관련 회귀, 별도 독립 검토, 파일별 커밋 및 로드맵 갱신을 포함한다.
이 범위는 실제 Persistence 구현과 신청 시각 기록 및 제품 성능 측정까지 확장하지 않는다.

## Persistence 단계 진행 승인

사용자는 이후 Persistence 테스트 작성과 RED 확인을 승인했고, 그다음 Adapter와
페이지/일괄 집계 쿼리, 신청 변경 시각 저장 구현, GREEN과 회귀 및 독립 검토,
파일별 커밋과 로드맵 갱신 범위를 별도로 승인했다. initial-code의 현재 파일 묶음은
AI가 직접 작성한다. 실제 사용량 한도로 구현 담당이 중단됐을 때 제품 파일 변경은 없었으며,
호출 가능 상태와 사용자 재개 지시를 확인한 뒤 같은 범위를 이어간다.
이 범위에서 Claude 종료 리뷰와 제품 SQL/HTTP 성능 기준선 측정까지 완료했다고 보지 않는다.

## 최초 Persistence 구현의 내부 선택

목록은 필요한 경기 필드와 게임 이름만 JOIN한 SQL로 읽고, 페이지 경기 ID 목록의
신청 집계는 GROUP BY로 일괄 조회한다. 전체 경기 도메인과 명단을 복원할 필요가 없어
JDBC 조회 모델을 사용했다. 이는 성능 실측 후 CTE를 선택한 결과가 아니라 정상 기준선 구현이다.
페이지 offset은 long으로 계산하며 현재 SQL 수와 실행 시간은 후속 실제 측정으로 확인한다.

V8의 updated_at은 시간대 없는 nullable 컬럼에 UTC를 저장한다. 기존 행은 null이며
신규 신청, 성공 재신청과 최초 승인에서만 실제 시각을 마이크로초 정밀도로 기록한다.
재신청 bulk 쿼리에도 시각을 명시하고, 목록 응답에서는 UTC Instant로 복원한다.
집계 시 count(updated_at)과 전체 행 수가 같을 때만 max(updated_at)을 반환한다.

## 실제 HTTP 통합 단계

사용자의 다음 진행 지시로 실제 공개 HTTP 통합 테스트를 작성한다.
보안 설정과 Controller, Service, 실제 DB를 Mock 없이 연결해 조회 계약을 검증하고
관련 회귀 및 독립 검토, 파일별 커밋과 로드맵 갱신을 진행한다.
기존 계층 구현이 완성돼 첫 실행부터 GREEN일 수 있으며 실패를 만들기 위해 코드를 제거하지 않는다.
현재 단계는 실제 SQL/HTTP 성능 기준선 측정이나 CTE 채택을 포함하지 않는다.

## 제품 기준선 측정 단계

사용자의 다음 진행 지시로 이번 목록 API의 테스트 전용 SQL/HTTP 계측을 AI가 직접 작성한다.
제품 조회 로직은 변경하지 않고 H2의 별도 테스트 DB와 실제 TCP HTTP 요청으로 측정한다.
fixture 저장과 워밍업을 원시 측정 샘플에서 제외하고 JDBC 실행 수 및 실행 시간,
서버 처리 시간과 클라이언트 왕복 시간을 구분한다. 독립 검토와 회귀, 파일별 커밋 및
로컬 로드맵 갱신까지 이번 범위에 포함한다. MySQL 대용량 수치, CTE의 우위 또는
과거 포트폴리오의 개선 결과를 이번 측정으로 확인했다고 해석하지 않는다.
