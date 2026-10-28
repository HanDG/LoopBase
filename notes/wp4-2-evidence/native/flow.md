# WP4.2 native DevTools operation

2026-10-28. Official DevTools CLI + actual mouse interaction, owned copy `WP4.2-isolated`, port 18942 / database `loopbase_wp42_20261028`. Other user projects were not operated. `session.jsonl` records read-only runtime observations and actual form/element actions. No setData, page-method invocation or token injection substitutes for UI evidence.

## Observed flows

1. Owner registered 人工虚构甲 with original note/contact date. Business save succeeded independently of simulated AI waiting. Current-source regeneration displayed READY, simulated badge, expanded evidence and source navigation (`02`, `03` screenshots).
2. Empty-name validation retained phone. Valid 人工虚构乙 with empty note displayed EMPTY and made no call (`04`). Editing original note/contact date saved successfully; prior AI became stale.
3. During the explicit eight-second test-only wait, clicked Stop waiting. Unknown state retained the operation. Check original operation recovered READY without a new row: both checkpoints contain four rows and identical original operations (`05`, `06`). Switching history/overview retained facts and pending identity.
4. Saved a long original note and date 2026-11-03, contact version 3. Old interpretation became STALE (`07`). Original preview/expansion remained readable (`16`).
5. Test-only BEFORE UPDATE fault on the derived AI table caused an actual HTTP 500 after provider simulation. Business still showed saved and parent business unknown stayed false; AI unknown was true (`08`). Removed trigger/function and restarted only the owned backend. Check original operation returned PROVIDER_UNKNOWN after deadline (`09`), with the same fifth row and original facts; DB row remains RUNNING with full unknown reserve. No automatic new call.
6. Actual logout/identity switching to dentist with default briefing closed showed no briefing, but permitted original note access with a distinct actor/scope and no owner result (`11`, `12`). Owner enabled briefing only, through actual switch/save/confirmation (`13`). Dentist saw deterministic facts with Point hidden and generated its own simulated briefing (`14`, `15`). All four access combinations are covered by HTTP tests; native exercised these two combinations.
7. Restarted owned jar without fixture classpath, using production organizer/source. Clicking an old cached Generate button returned PRIVACY, simulated=false, canGenerate=false (`17`). Original note/date/version remained unchanged. Homepage also hid earlier simulated results. Three privacy checkpoints retain exactly six simulated rows; **zero real provider calls from this native database**.

`verify-flow.py` independently checks row identity, unchanged facts and retained unknown reservation. `verify.py` checks production jar/classes, copied current UI, production-only command line, V12 / 34 tables and removed fault. Source-copy equality does not prove VM byte identity; actual observations above provide behavior evidence.

## Limits and tooling diagnostics

Runtime systemInfo measured 390px iPhone 12/13 Pro, window 390×753. 320px and physical device remain unmeasured; no pixel-perfect or real-device claim. Screenshots are snapshots and some capture transient waiting states; scalar observations/checkpoints establish final state. Windows lock screen interrupted two earlier segments; no actions bypassed it, user unlocked before continuation. Custom-component buttons required real mouse clicks. CLI navigation timeout and selector quoting diagnostics remain in audit; subsequent current-page observations prevented blind duplicate mutations. A pre-existing tag-selector component warning was fixed to explicit action classes and current copy rebuilt.

Simulated fixtures are test classpath only, not real LLM acceptance. Real artificial-only provider results are separately in `../live/`. No real customer/derived data sent, real WeChat/OA/phone authorization/clinic approval/production release tested.
