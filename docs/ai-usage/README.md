# Iteration 2 AI usage (roll-up)

Per-person records for iteration 2. Each file lists the tool, how tokens were measured,
sessions, and which source files carry AI markers. Numbers must come from the tool
(`/cost`, usage dashboard, or session log). Do not invent or copy totals from another person.

| Person | Workstream | File | Tokens recorded? |
| --- | --- | --- | --- |
| Siri Du | W3 | [siri-du.md](siri-du.md) | Yes (`/cost`) |
| Tushar Mittal | W2 | [tushar-mittal.md](tushar-mittal.md) | Yes (Claude Code session-log usage sums) |
| Owin Gong | W4 | [owin-gong.md](owin-gong.md), [owin-gong-client-cli.md](owin-gong-client-cli.md) | Yes (Codex session log deltas) |
| Tanmay Agrawal | W1 / docs roll-up | [tanmay-agrawal.md](tanmay-agrawal.md) | Account-wide monthly Cursor totals; Strata-only unavailable |
| Dev Bahl | W5 | [dev-bahl.md](dev-bahl.md) | Yes (GitHub Copilot + Codex measured totals) |
| Shun Yan | W6 | [shun-yan.md](shun-yan.md) | Yes (Codex cumulative `token_count` delta) |

Iteration 1 per-milestone notes remain under `docs/m1-ai-usage.md` through `docs/m5-ai-usage.md`
and `docs/M4-AI-NOTES.md`.

## Marker check

Source and test files that mention AI assistance are listed in each person's file.
A repo-wide search for `AI-generated` / `AI-assisted` under `src/` and `docs/` should match
those lists. New AI-touched files must get a marker and a line in the author's usage file.
