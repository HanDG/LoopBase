# WP4.2 implementation evidence

## Current evidence (2026-10-28 continuation)

This section supersedes the older pending-quota/locked-native checkpoint below. User authorized 10 real calls / 3 CNY (daily10), desktop unlocked. `full-backend-resume.log`, `full-resume-reports.json`, `resume-gate-report.log`: **901 / 37 reports / all 27 IT classes**, zero failures/errors/skips. `resume-focused*`: 57; `punctuation-red.log` is the presentation counterexample before fix. `component-resume.log` 149, `wp41-resume.log` 116 and `page-regressions-resume.log` passed.

Native: [actual operation record](native/flow.md), screenshots 02–17, official `session.jsonl`, row/checkpoint checks `verify-flow.py` / `.log`, package/current copy proof `verify.py` / `verify-resume.log` / `runtime-proof.json`. `uiRuntimeVerified:false` deliberately means no VM byte-identity attestation; actual rendered/interactive observations are separately recorded. 390px measured; 320px and physical device unmeasured. Test-only final-write fault removed. Six native simulated rows, zero actual API calls.

Real: [semantic review](live/semantic-review.md), `results.json`, `results-date-capture1.json`, `accounting.json`, `verify-real.py` / `.log`. Six real calls (five READY, one rejected), empty zero-call; successful date new-op retry and same-op replay retained. Conservative peak-rate ledger settlement0.006282 CNY, not invoice actual debit. `budget-blocked-*` retains old authorized1/1 refusal. All model inputs newly artificial; normal saved mode disabled. No further paid test needed. Fresh independent implementation acceptance pending.

## Earlier checkpoint retained

2026-10-28. Base `af55000`. Root Codex is the single implementation/evidence writer; actual model identifier unavailable. Approved plan v0.2, user authorized implementation, native DevTools and independent acceptance. Real LLM testing is authorized only for newly authored synthetic fixtures within the local env limits. Never print/copy credentials into evidence.

HTTP/PostgreSQL, Page/WXML, official DevTools and real provider results are separate seams and evidence sets. Backend/DB/scripts run in Ubuntu-Hermes. The existing database-source privacy prohibition remains enforced for every provider.

Latest safe env read: CNY, daily 10, this run at most 1 call / total 1. The user confirmed RMB. The saved application mode remains disabled. Real testing uses a separate fixed artificial-facts launcher; it cannot raise these caps or read clinic records as model input. Peak-rate reservation is 2.105344 CNY with a conservative 1,048,576 input ceiling and 1,024 output ceiling. A 1 CNY run cannot reserve one request. No credential validity or real model success has been established.

The official pricing was checked on 2026-10-28: [DeepSeek models and pricing](https://api-docs.deepseek.com/zh-cn/quick_start/pricing/) lists deepseek-flash, 1M context, peak cache-miss input 2 CNY / million tokens and output 8 CNY / million tokens. No cache or off-peak discount is assumed. The runner rounds the input ceiling upward to cover either interpretation of 1M. Pricing is only verified for this selected service, not every compatible provider.

Native DevTools is partially exercised in the separately owned `loopbase_wp42_20261028` database / port 18942. The owner actually selected the fake identity, registered an artificial customer and note/date, saved successfully, and observed a separately RUNNING simulated interpretation. The desktop then showed the Windows lock screen; mouse interaction is paused pending user unlock. The backend has since been rebuilt/restarted, all 14 prior fact tables plus the derived/accounting table match their before snapshot, and the copied UI sources match current source. This filesystem/package proof does not prove the locked simulator rendered the final changes: neither the earlier screenshot nor that save is final native acceptance. No Page setData/callMethod or token injection was used as UI evidence.

## Evidence inventory

- `red-http.log`: original 404 before the endpoint existed.
- `service-tests-initial.log`: reproduced transaction rollback-only / unauthorized finalization defect; fixed outside the failed transaction.
- `parent-boundary-red.log`, `home-order-red.log`: failed assertions before synchronous component invalidation and fact-first ordering.
- `quote-red.log`, `quote-storage-red.log`: original output-reference gap and compiled pre-fix duplicate-note storage assertion. Quote persistence now uses source offsets; current source reconstructs the exact quote.
- `component-check.cjs` / `.log`: 149 checks, including pending recovery, synchronous parent/home navigation and the in-flight 200/401/403/network ownership matrix. `component-negative.log` deliberately removes ownership and fails. No real network.
- `wp41-regression.log`: 116 checks against the current patient / briefing pages. `page-regressions.log`, `t10-check.log`: existing calling-page and T7/T10 wrappers. `t10-direct-legacy.log` is the old direct queue-index harness failure; WP4.1's existing wrapper isolates its additional briefing request and passes without rewriting historical tests.
- `migration-provider-output.log`: 34 checks, including V11→V12 equality of all 33 prior tables and protocol / output checks at that point.
- `budget-permission-tests.log`: 15 HTTP/PG invocations, including two observed PG lock waiters before the final-reservation race, source/session changes and permission closure during provider wait.
- `full-backend-pre-quote.log`, `full-pre-quote-reports.json`: 894 tests / 37 reports / all 27 concrete IT classes, zero failures/errors/skips. This broad run preceded the final source-offset storage change.
- `full-backend-final.log`, `full-final-reports.json`, `final-gate-report.log`: final frozen implementation and all six new boundary cases, **900 tests / 37 reports / all 27 concrete IT classes**, zero failures/errors/skips. This is the latest complete gate result.
- `final-focused.log`, `final-focused-reports.json`: current compiled source, 56 tests in the five affected service/output/protocol/architecture classes, zero failures/errors/skips. Six new boundary cases were added after the earlier 50; neither subset is a new full-suite total. `post-quote-focused*` retains that earlier 50. `quote-storage-green.log` also passes against current compiled classes; `package-final.log` is packaging only, not another test run.
- `native/`: only isolated artificial UI/runtime fixtures and official CLI audit. `snapshot-before/after.json` and `runtime-proof.json` prove unchanged facts, current jar/classes/isolated fixture and source-copy equality; `uiRuntimeVerified` remains false. Tests have no billing effect; simulated accounting is not real API spend.
- `live/`: fixed artificial-only runner, one persistent test-run identity and isolated database; no reset or new run-id to bypass earlier reservations. `results.json`, `accounting.json`, `check.log`, `preflight.json` show five BUDGET rejections plus one empty-note zero-call case, zero provider calls/rows/spend. This executed preflight is not real-model semantic acceptance.

Compile/fixture failures are retained (`*-initial.log`, `*-compile.log`) separately from product red tests. Earlier focused counts are not summed as a new full-suite total. See the implementation verification record for the latest gate result and remaining native / external acceptance.

`source-boundary-fixture-initial.log` is a fixture expectation failure: rescheduling between two future dates correctly left today's briefing unchanged. The fixture was corrected to distinguish moving an original today appointment out (STALE) from an unrelated future-to-future move (READY); no product code changed. The added midnight case uses an isolated source-clock metadata boundary, not an OS/database clock change. `native/setup.log` also retains an initial shell quoting diagnostic in its new-database precheck; `CREATE DATABASE` still prevented overwriting any existing database. The script now assigns/checks that query separately and fails closed.
