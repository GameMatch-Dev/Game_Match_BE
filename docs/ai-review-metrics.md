# AI Development and Review Metrics

This is an experiment log, not a scorecard. Record facts from tool output; leave an unavailable field as `UNAVAILABLE` rather than estimating it.

## Per-task record

### 2026-11-24 참가 신청 API 종료 검증

- 기준: main3425093, 참가 신청 초기 구현c9db48c. 실제 JWT HTTP 통합17개 통과.
- Codex 독립 리뷰는 재신청 경합을 지적했다. H2 독립 트랜잭션 테스트에서 성공1건을 기대했지만2건 모두 성공하는 RED를 확인했다. 조건부 UPDATE/refresh 수정 뒤 HTTP17+경합1+Persistence17=35개 통과.
- Claude 읽기 전용 직접 리뷰: 유효 structured_output4건. ACCEPT2(동시 재신청, 팀원별 조회 증가), REJECT2(응답 PENDING 추가, 이번 범위의 FK 차단 요구). 경합은 Codex와 중복된 동일 결함이므로 두 결함으로 합산하지 않는다.
- Claude 비용$0.273115,139.607초,input2/cache creation30513/cache read0/output12773(thinking10833). Claude 주간 잔여 UNAVAILABLE. 호출 전 Codex 주간 잔여85%,5시간 잔여4%. 사용자가 이번 자료의 Anthropic 전송을 명시 승인했다. 리셋/크레딧 사용 없음.
- 일괄 조회 테스트 선행 컴파일 RED8errors 후 대상62개 GREEN. 실제 SQL은 영속성 문맥 캐시의 영향을 받으므로 이전 저장소3N호출을 3N SQL이라고 단정하지 않는다. 냉각된 프로필3개 일괄 조회 최대3쿼리, 빈 입력0쿼리 회귀 테스트를 추가했다.
- Claude 수정 후 재호출은 하지 않았다. 두 수정에 대한 독립 Codex 재검토 추가 findings 없음. 항목별 근거와 한계는 `docs/match-request-api-end-review.md` 참조.
- 최종 전체 회귀:267개,실패0/오류0/생략0,exit0,Gradle39초(도구39.535초). 기존 생성 API 통합6개도 포함한다. MySQL 실행 검증을 뜻하지 않는다.

| Date | Jira / scope | Baseline | Mode | Codex agents | Claude round | Test result | Confirmed defects found | False positives | Codex usage / cost | Claude usage / cost | Elapsed time | Decision / notes |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 2026-08-31 | Workflow restored after rollback | `95d058c` | Baseline setup | navigator, analyst, contract | not invoked | not applicable | 0 | 0 | UNAVAILABLE | UNAVAILABLE | UNAVAILABLE | No product-code change; first comparable feature run pending. |
| 2026-09-01 | GM-31: 내 게임 프로필 조회 | `95d058c` | Claude direct review | implementer, test engineer, independent reviewer | round 1 | `./gradlew.bat test --no-daemon`; 18 XML reports, no failure/error entries | 1 low: redundant GameUser re-query (ACCEPT) | 0 | Codex: UNAVAILABLE | Claude: input 16,731 + cache 28,467; output 7,690; $0.1951278 | 83.2s | Weekly remaining quotas are not exposed. Claude was read-only, found no contract/security defect; adapter query cleanup dispatched. |
| 2026-09-01 | GM-31: adapter query cleanup | `a73aaf7` | Claude finding remediation | implementer, test engineer, independent reviewer | no second Claude round needed | `./gradlew.bat test --no-daemon`; 18 suites / 85 tests / 0 failures / 0 errors | 1 accepted Claude finding resolved | 0 | UNAVAILABLE | UNAVAILABLE | UNAVAILABLE | Weekly remaining quotas are not exposed. Test engineer and independent reviewer both approved the one-file refactor; behavior is unchanged and redundant GameUser lookup is removed. |
| 2026-09-01 | Next API discovery | `3085b6d` | Planning preflight | navigator pending | not invoked | not applicable | pending | pending | UNAVAILABLE | UNAVAILABLE | pending | Weekly remaining quotas are not exposed; navigation is read-only and selects no API contract without human approval. |
| 2026-09-01 | GameUser search contract analysis | `3085b6d` | Planning preflight | backend analyst pending | not invoked | not applicable | pending | pending | UNAVAILABLE | UNAVAILABLE | pending | Weekly remaining quotas are not exposed; analysis is read-only and does not create an implementation scope without human approval. |
| 2026-09-01 | GameUser search API contract | `3085b6d` | Contract preflight | API contract agent pending | not invoked | not applicable | pending | pending | UNAVAILABLE | UNAVAILABLE | pending | Weekly remaining quotas are not exposed; the contract requires human approval before any implementation scope is created. |

## 2026-11-23 GM-34 closure

- Baseline3b8ee99, existing human-authored tracked changes; analyst, independent test engineer and independent reviewer separated.
- Executed tests: `.\gradlew.bat test --rerun-tasks`, exit0,35s,148 tests,failures/errors/skipped0.
- Claude direct static review: valid structured_output,3 findings,ACCEPT0/REJECT3; adjudication in `docs/GM-34-api-end-review.md`.
- Claude usage: input2/cache creation23162/cache read0/output16351; $0.27392;168.217s.
- Codex pre-dispatch weekly remaining91%,5h44%; pre-Claude weekly90%,5h38%; Claude weekly quota UNAVAILABLE. No reset/credits used.
- Explicit human approval covered sending GM-34 requirement/diff/context/test evidence to Anthropic after automatic approval review initially blocked it.
- Integration into GM-35:192 tests passed,40s; duplicate shared JSON handler removed; independent integration review found no further issue.
- Actual MySQL concurrency/snapshot validation was not performed. No main merge or deployment.

## Comparison rules

Use comparable tasks or known-defect cases. Hold the requirement, Git baseline, acceptance criteria, test command, and review time budget fixed. Track:

- task success and required-evidence completeness;
- confirmed defects found and defects missed;
- false positives;
- input/output tokens or provider-reported usage and cost;
- elapsed time, number of calls, and rework rounds.

Review routing is a hypothesis, not a conclusion: use Claude only where the measured added defect detection justifies its latency and usage.

## 2026-11-23 GM-35 API end review

Human approved this API review and remediation despite weekly Codex37%, ClaudeUNAVAILABLE.
Codex independent review identified P2 fractional JSON coercion; HTTP reproduction returned201
for four fractional integer fields. ACCEPT and fixed using accept-float-as-int:false in main/test.
Separate test engineer identified TEAM/INDIVIDUAL persistence mapping and past datetime HTTP400/DB0
coverage gaps; both ACCEPT and implemented. Targeted integration6 pass; WebMvc26 pass.
Final lead execution `.\gradlew.bat test` exit0,31s,184 tests,failures/errors0.
Test agent subsequently reached actual provider limit. No reset used. Codex final post-fix independent
review not executed. Claude calls below were approved, tool-free and no-session-persistence.

| Attempt | Result | Provider reported usage | Total cost | CLI time |
| --- | --- | --- | --- | --- |
| Direct | Empty result; incomplete, no findings adjudication possible | input2/cache creation51170/cache read3293/output13762 | $0.3806556 | 155.405s |
| Compact retry | Tool-call request text instead of findings; incomplete; tools not executed | input2/cache creation12540/cache read3293/output2965 | $0.0876626 | 34.809s |

No valid Claude defect report or clean review was received. Stop repeated calls; API review completion
is pending. Raw outputs: task-local gm35-final-review/claude.json and claude-retry.json.
Codex last exposed weekly remaining34%, ClaudeUNAVAILABLE; per-agent token usageUNAVAILABLE.

### Diagnostic recovery and scoped remediation

After CLI diagnosis, explicit static-review system prompt with dontAsk, tools disabled,
safe-mode and JSON Schema returned valid structured findings on the real API input.
Cost$0.152864,CLI114.663s; input2/cache creation9460/cache read0/output10792.
ACCEPT Medium global coercion blast radius: reverted global YAML change and restricted float
rejection to CreateFriendlyMatchRequest fields via Jackson3 deserializers.
ACCEPT Low ordinal response mapping fragility: explicit exhaustive response switches replace ordinal.
REJECT only the finding's overstatement that current fixed-value mapping integration tests would
necessarily all pass after enum reorder; tests assert API numeric values directly.
User explicitly requested reuse of completed Codex review; no full Codex re-review performed.
Latest full regression after both remediations184 pass,exit0,35s.
Scoped Claude re-review returned one Medium finding requesting integer strictness in other APIs.
REJECT as scope expansion/reversal of prior accepted scoped remediation: the old pre-task baseline
had no global strictness guarantee. No evidence of regression in the four fixed create fields.
No residual ordinal finding. All original accepted findings resolved; no clean/empty-report claim.
Re-review cost$0.111077,CLI108.864s,input2/cache creation3241/cache read0/output9543.

## 2026-11-23 JWT Resource Server migration

Scope: user-approved replacement of custom JWT filter with Spring Resource Server; excludes hostGameUserId validation and usage-policy edits. Human explicitly approved this review batch below the local usage threshold.

| Stage | Evidence / result | Usage | Duration |
| --- | --- | --- | --- |
| Codex independent review | No actionable implementation defect | Weekly remaining before 44%, after batch 42%; token usage UNAVAILABLE | UNAVAILABLE |
| Separate test engineer | XML 160 tests, 0 failures/errors/skips; ACCEPT P2 missing expiry and issuer HTTP cases | Same Codex quota; token usage UNAVAILABLE | UNAVAILABLE |
| Remediation and independent recheck | Added two tests; targeted JWT suite 9 pass, exit 0; no new findings | Same approved scope | Gradle 20s |
| Claude direct attempt 1 | Incomplete output without findings JSON; not a completed review | Reported input 2, cache creation 16,599, cache read 3,293, output 3,265; total cost $0.1096226 | CLI 37.075s |
| Claude direct retry | findings: []; no standalone actionable finding | Reported input 2, cache creation 14,334, cache read 5,652, output 9,939; total cost $0.1678384 | CLI 100.943s |

Product regression evidence: `.\gradlew.bat test`, exit 0, 37s, 160 tests pass before the two test-only additions. Latest targeted execution: JWT suite 9 pass. Do not report a newly executed 162-test full suite. Claude reviewed the unchanged product diff and pre-addition test evidence; the final two tests were reviewed independently by Codex. Provider weekly Claude quota UNAVAILABLE. Both Claude calls used the fixed read-only helper with no tools and no persisted session. Raw outputs are in the task-local `jwt-review` folder; CLI total cost includes auxiliary model usage.

## 2026-11-24 Host roster API end review

Scope: `main...b9a3843`, optional creation roster and PUT host-roster API. User explicitly approved
this end-review batch below the weekly threshold and transfer of the prepared source bundle to Anthropic.
Product/test files were unchanged. Existing regression evidence: 344 tests / 35 suites pass, exit 0,
44s; separately audited against source timestamps and logs without a new test execution.

| Stage | Evidence / result | Actual usage | CLI duration |
| --- | --- | --- | --- |
| Codex full independent review | Initial actionable findings 0; separate test audit no blocking gap | Start weekly remaining 42%, 5h 79%; after first review stage 40%, 5h 68%. Token counts UNAVAILABLE | UNAVAILABLE |
| Claude direct helper attempt | Invalid result: plan-file delivery statement, no findings array; not a completed review | Input 2, cache creation 79,139, cache read 3,293, output 18,754 (thinking 18,689); cost $0.5636086 | 199.435s |
| Claude static JSON retry | Valid findings 2: Medium 1, Low 1 | Input 2, cache creation 76,917, cache read 0, output 18,125 (thinking 16,861); cost $0.5477770 | 190.504s |
| Codex finding adjudication | ACCEPT orphan-host-user check gap, downgrade to P3; REJECT duplicated validation as product defect, retain maintenance note | Before adjudication weekly remaining 38%, 5h 53%; tokens UNAVAILABLE | UNAVAILABLE |

CLI-reported total cost **$1.1113856**, summed CLI duration **389.939s**, wrapper wall time **393.901s**.
Primary review model: `claude-sonnet-5`. CLI modelUsage also reports auxiliary Haiku calls; those costs
are included in the total but their tokens are not folded into the primary usage fields above.
Claude weekly remaining quota UNAVAILABLE; no resets or credits consumed. The first attempt used
the repository helper and fixed template. The retry used the same prepared fixed-template prompt,
static reviewer system text and JSON schema with dontAsk/no tools/safe mode/no persisted session;
repository helper source was not changed. No Codex self-review reasoning or full chat was supplied.

The one accepted conditional consistency gap was initially found by Claude, then independently
confirmed by Codex. Validation duplication was already a Codex maintenance observation, not a new
standalone actionable Claude finding. No general model-quality advantage is inferred from one case.
Accepted P3 was not remediated at this initial review; no Claude source-change re-review was run. Source/Jira and runtime limits,
exact evidence and finding decisions are in [host roster end review](host-roster-api-end-review.md).
Final account quota check: Codex weekly remaining 37%, 5h remaining 48%; Claude weekly UNAVAILABLE.

## 2026-11-24 Host roster P3 remediation follow-up

User explicitly approved the entire P3 remediation below the weekly threshold: RED reproduction,
minimal Adapter fix, executed regression and independent Codex review. No extra Claude call was made.

| Stage | Executed evidence | Usage / duration |
| --- | --- | --- |
| RED reproduction | 23 tests: 20 pass, 3 fail because no exception; failures 3/errors 0/skips 0, exit 1 | Gradle 24s; start Codex weekly remaining 36%, 5h 44% |
| Minimal correction | UserJpaRepository exists check, canonical IllegalStateException, mapping before managed roster mutation | Product changes only FriendlyMatchPersistenceAdapter; no input UseCase dependency or new public error mapping |
| GREEN and regression | Targeted 23/23, exit 0, 25s; full 347/347 across 35 suites, exit 0, 40s | Failures/errors/skips all 0; exact wrapper durations 26.0028s and 40.8841s |
| Separate Codex review | No actionable remaining finding in the correction; conditional CR-1 resolved | End account weekly remaining 32%, 5h 17%; Codex token counts UNAVAILABLE |

The original Claude discovery and $1.1113856 cost remain unchanged, not overwritten as a new Claude
validation. No Claude post-fix review, new external transmission, reset, operational DB action or merge.
Runtime evidence is H2; HTTP invariance tests use ambient test transactions and do not by themselves
establish independent request commits. Existing nonambient creation rollback test remains in the full suite.

## 2026-11-25 Match request approval API end review

Product review baseline: a570a6b..036876d, 44 files. User approved this whole end-review scope
and the external transmission at Codex weekly remaining 7%; Claude weekly quota UNAVAILABLE.
No reset, full conversation or secret configuration was used. Jira and Notion access gaps are recorded.

| Stage | Result | Executed evidence / usage |
| --- | --- | --- |
| Codex independent whole-API review | No actionable product finding | Separate reviewer; exact Codex tokens and review elapsed time UNAVAILABLE |
| Separate evidence audit | Confirmed 429 tests / 41 suites, failures/errors/skips 0 | Gradle 38s, exit0; run preceded the final three unchanged test-file commits; no execution-time source hash snapshot |
| Claude helper direct | Invalid final format: plan-file narrative, not findings JSON | 267.521s, $0.8500216; input/cache creation/cache read/output 2/125281/3293/25230 tokens |
| Same-source static JSON retry | Valid findings 2: High1, Medium1 | 222.479s, $0.8071010; input/cache creation/cache read/output 2/122773/0/22003 tokens |
| Claude total | One valid review and one format failure | CLI 490.000s, $1.6571226; wrapper wall 497.932756s; sonnet-5 primary plus haiku-4-5 auxiliary costs included |
| Adjudication | Product ACCEPT0 / REJECT2 | Separate Codex reviewer confirmed both decisions; stale workflow metadata in supplied requirement acknowledged and corrected separately |

CR-1 inferred unauthorized implementation from an obsolete learning-mode-pending paragraph in the
review input. The user had actually selected initial-code and explicitly authorized each named scope.
This is a coordinator input-preparation defect, not an unapproved product implementation. Original
input is retained and a correction added; Claude was not rerun on that correction.

CR-2 treated the normal TEAM closed-state 409 as a contract mismatch and the opponent guard as
untested. Contract does not require the opponent reason to precede not-recruiting, and Service test
line242 covers RECRUITING plus opponentApproved. Changing TEAM to remain recruiting would conflict
with the approved policy. No product code changed after review; no extra test run was needed.

The raw model narration about unspecified issues from the invalid first attempt is not counted as
findings. Exact CLI cost is provider metadata, not a separately checked billing statement. Do not infer
general model quality superiority from this case. Repository helper was not modified. Read-only
retry changed output enforcement and static system instructions, retaining the fixed requirement/diff/
context/test template and tool denial. No product-source re-review was run.

H2 evidence includes independent commit/rollback2 and actual HTTP concurrency3. MySQL runtime,
FIFO and performance comparison remain unverified. Full finding decisions and limits are in
[approval API end review](match-request-approval-api-end-review.md).

## 2026-11-25 Hosted list product baseline

User authorized AI direct writing for this named measurement stage within the initial-code flow:
test-only instrumentation, executed baseline, regression, separate review, file-sized commits and
local roadmap update. Production sources and dependencies were unchanged. Analyst, implementer,
test engineer and independent reviewer were separate agents; no Claude call was made in this stage.

- Account Codex weekly remaining at implementer dispatch: 89%; reviewer continuation 87%;
  test engineer continuation 86%. Claude weekly quota UNAVAILABLE. No reset invoked.
- Target GREEN: one test, 29s. Actual loopback TCP 175 requests, 150 measured samples.
  SQL counts size1/size20/beyond/empty/missing: 6/6/5/4/1, all SELECT.
- First execution failed in fixture generated-key handling, corrected to request only ID.
  This was measurement setup failure, not a product TDD RED.
- Separate review found two P2 measurement defects: SQL normalization included in JDBC timing,
  and nonmonotonic fixture times inconsistent with reversed-ID expectations. Both corrected
  and independently confirmed; no remaining actionable finding in the three test files.
- Full regression: 494 tests / 47 suites; failures/errors/skips 0, exit0, Gradle 1m6s.
- Raw first-success summary, CSV, H2 plans and source hashes are preserved separately from
  full-regression remeasurement. Exact agent tokens and Claude usage for this stage UNAVAILABLE.

See [measurement and limits](measurements/hosted-list-baseline.md). H2 serial samples do not establish
MySQL performance, large-scale load capacity or CTE superiority. Whole-API end review is pending.

Final account check after this measurement stage: Codex weekly remaining 85%, 5h remaining 3%; Claude weekly UNAVAILABLE. No reset invoked.

## 2026-11-26 Hosted list API end review attempt

- Source review: base8197657..8401935, 35files. Separate Codex whole-API reviewer found no
  actionable defect. Existing executed evidence remains494tests/47suites,fail/error/skip0,exit0,66s.
- Jira hosted/주최 search returned no issue; GitHub branch PR search returned no PR.
  Notion fetch repeatedly required authentication. Approved local contract remains the review input.
- Automatic approval initially rejected private-source transmission because current-scope consent
  was absent. No Claude process ran in that rejection. User then explicitly approved this API's
  Anthropic transmission; fixed-template repository helper was invoked with no tools/plan/no session.
- Pre-call quota: Codex weekly remaining84%,5h98%; Claude weekly UNAVAILABLE. No reset invoked.
- Claude execution failed: exit1,is_error:true,HTTP403,terminal_reason api_error. Organization
  disabled Claude Code subscription access. Existing API key/auth token/helper unavailable.
- CLI cost$0;duration2.018s,API0s,wrapper7.7389606s;input/cache creation/cache read/output all0.
  No valid review or findings, so ACCEPT/REJECT counts are not applicable, not zero-defect evidence.
- No repeated call, product change, extra test execution, push or merge. Review remains pending
  authentication repair. Exact Codex review tokens/duration UNAVAILABLE.

See [end-review status and limits](hosted-list-api-end-review.md).

End account check: Codex weekly remaining84%,5h96%;Claude weekly UNAVAILABLE. No reset invoked.

### Hosted list authentication retry at user request

2026-11-26T12:57:58Z: same helper and unchanged input, exit1/HTTP403 organization subscription
access disabled again. No valid review. CLI0.735s/API0s/wrapper3.059599s, cost$0, all tokens0.
Both actual calls together cost$0; neither counts as a completed review. Before retry Codex weekly
remaining84%,5h95%;Claude weekly UNAVAILABLE. No reset or authentication configuration change.
Raw retry result/log/meta are separately preserved in hosted-api-end-review/claude-retry1*.

### 2026-12-07 Hosted list authentication retry

User requested retry; source diff8401935..2c38ea1 contains no src changes. Same approved materials
and repository helper. Pre-call Codex weekly remaining70%,5h97%;Claude weekly UNAVAILABLE.
Failure changed to OAuth session expired and could not be refreshed, exit1; no valid findings.
CLI0.609s/API0s/wrapper3.3500355s, cost$0, all tokens0. Prior403 resolution is not established.
No reset, login change, product edit or test rerun. End quota weekly70%,5h96%.
Raw evidence preserved under hosted-api-end-review/claude-20261207*.

### 2026-12-07 Hosted list authenticated end review

User resumed after login. Same approved requirement/src diff/context/test evidence; no product or
test changes since8401935. Existing494tests/47suites/exit0/66s evidence was not rerun today.

| Attempt | Result | CLI seconds | Cost USD | Input/cache creation/cache read/output |
| --- | --- | --- | --- | --- |
| Repository helper direct | Format failure: plan narrative, no findings JSON | 190.929 | 0.5445696 | 2/76482/3293/18004 |
| Same-source schema retry | Valid findings2: Medium1,Low1 | 240.543 | 0.5723060 | 2/74142/0/21779 |
| Total | One valid review | 431.472 | 1.1168756 | Primary-model tokens above; auxiliary costs included |

Wrapper total435.8049787s. Sonnet5 primary plus Haiku auxiliary costs included in CLI metadata;
not a separately checked bill. Direct used helper/no tools/plan/no persisted session. Retry retained
the fixed template and same four inputs, adding static JSON system/schema enforcement with dontAsk,
no tools/safe mode/no session; helper unchanged. No first-pass narration or Codex reasoning in input.

ACCEPT1: reactivation bulk timestamp is recomputed after refresh and may cause extra scalar UPDATE.
Codex independent reviewer confirmed path; scoped as P3 improvement, not correctness failure.
SQL update count has not been reproduced; remediation is pending, not completed or performance-proven.
REJECT1 as required correction: three profile-check queries already separately documented from
three listing queries; exists-only design remains an optional future choice, not an N+1 defect.
No product change or source re-review performed. Both decisions independently checked.

Quota before direct: Codex weekly70%,5h96%;before schema retry69%,5h93%;before disposition agent68%,
5h86%. Claude weekly UNAVAILABLE throughout. No reset invoked. Exact Codex review tokens/duration
UNAVAILABLE. Prior authentication failures all cost0 and do not count as completed reviews.
See [finding evidence and next test](hosted-list-api-end-review.md).

End review-stage quota: Codex weekly remaining68%,5h84%;Claude weekly UNAVAILABLE. No reset invoked.

### 2026-12-07 Hosted list CR-1 remediation

User approved the named RED→minimal fix→regression stage, AI direct-writing exception under the
existing initial-code flow. Test writer, product implementer, executing test engineer and independent
reviewer remained separate. No new Claude call: post-fix re-review was optional, not claimed.

- RED: timestamp6cases,2fail(CANCELLED/REJECTED),error/skip0,exit1,Gradle24s.
  JDBC parent match_request UPDATE expected1/actual2; state/comment/UTC/new roster assertions passed.
  Initial narrow SQL regex missed bulk alias and falsely passed; corrected optional alias before
  final RED evidence. Fixture SQL and member-table DML excluded. Raw RED source hash preserved.
- Product fix2files: separate Entity.replaceTeamMembers, invoke only that after bulk and refresh;
  keep conditional winner check, UTC scalar value, roster replacement and saveAndFlush.
- Target GREEN6/6,exit0,27s. Full regression495tests/47suites,fail/error/skip0,exit0,49s.
  Prior request-race, approval-concurrency and independent rollback checks included.
- Independent review: no remaining actionable finding. Actual H2 parent UPDATE2→1 reproduced;
  throughput/lock latency/MySQL performance not measured. Prior first baseline kept unchanged.
- Quota at writer dispatchweekly68%,5h82%;review continuation67%,77%;product dispatch66%,71%;
  test engineer65%,64%. Claude weekly UNAVAILABLE. No reset invoked. Exact Codex tokens UNAVAILABLE.

Evidence: local hosted-cr1-red*,hosted-cr1-green*,hosted-cr1-full-regression*; see end-review document.

CR-1 end account quota: Codex weekly remaining63%,5h52%;Claude weekly UNAVAILABLE. No reset invoked.
