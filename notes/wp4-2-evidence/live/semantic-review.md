# Real provider artificial-golden review

2026-10-28. User explicitly authorized env max 10 calls / 3 CNY, daily 10 CNY unchanged. Saved ordinary application mode remains disabled. Key stays in ignored local env, absent from source/evidence. Fixed isolated run `wp42-20261028-first-live`; no reset or new run identity to evade limits. Only six newly authored artificial cases, no customer database as model input.

| Case | Observed / semantic assessment |
|---|---|
| Price enquiry | READY; preserves not decided and considering, no conversion asserted |
| Unanswered contact | READY; explicitly not reached, does not turn it into successful contact |
| Empty note | NOT_REQUESTED / EMPTY, no operation or external call |
| Contact date | First call refused INVALID_OUTPUT, no unsafe text displayed. Original raw rejected content was not retained, so exact provider defect is unknown. Explicit new date_capture1 operation READY with N1/D1, exact 2026-11-02 and original qualification |
| Partial redemption | READY; application 60, redeemed 20, remaining 40; coverage says no consumption data queried. No amount of consumption or automatic payment inferred |
| Incomplete history | READY; recorded count 2 with historical incompleteness, unknown date and no-record does not mean never occurred |

Author reviewed stored returned content above against fixed facts; independent semantic acceptance remains with non-author reviewer. Suggestions are conditional/read-only. Output is somewhat repetitive in the unanswered-contact case; no semantic distortion identified. Presentation joining punctuation was corrected after a failing public regression test, without changing original words, protocol or stored interpretation. Same original-operation replays re-rendered current output **without extra provider calls**, and accounting remains byte-identical.

Exactly **6 real calls**, five READY accounting rows and one refused; empty case zero. Requested and returned model deepseek-flash. Peak-rate conservative settlement **0.006282 CNY**, within authorized caps; this is internal usage×conservative rates, **not the provider invoice or actual debit**. Reservation per request 2.105344 CNY. Initial saved 1-call/1-CNY budget rejection evidence preserved as `budget-blocked-*`, superseded only after explicit user authorization.

`verify-real.py` checks outcomes, facts, counts, usage settlement and idempotent replay from recorded evidence; performs no HTTP. Test-only capturing decorator retained only the successful artificial date response content/model/usage, no headers, secret, reasoning or raw error response. No more paid calls are needed for this round. These six cases do not certify arbitrary LLM language correctness or authorize real customer data outbound.
