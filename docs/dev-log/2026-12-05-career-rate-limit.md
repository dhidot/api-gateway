# 2026-12-05 — Rate limit for the career API

## What changed
- `/api/career/**` now has a rate limit: **300 requests per minute per signed-in user** (`CAREER_RATE_CAPACITY`, `CAREER_REFILL_TOKENS`).
- Over the limit the gateway answers `429` and the request never reaches career-service.
- New bean `careerUserKeyResolver` in `RateLimitConfig`: key = `career|<user UUID>`.

## Why per user, not per path
Career paths contain ids (`/applications/12`, `/applications/13`, ...). A key per path would give every id a fresh bucket, so one user could get around the limit just by asking for different ids. One bucket for the whole API per user closes that gap. Same approach as the admin route.

## Why 300
Normal use stays far below it: the CV builder autosaves at most ~40 times a minute, and opening the dashboard makes a handful of calls. 300 only stops scripts or a broken client stuck in a loop.

## Order of checks
1. Security chain verifies the access token (no token / bad token → `401`, never counts against anyone's bucket).
2. Rate limiter takes one token from that user's bucket (empty → `429`).
3. Request forwarded to career-service.

## Tests
- `CareerRateLimitIntegrationTest`: limit is shared across different career paths, another user is not affected, requests without a token get `401`.
- Full suite: 71 tests, all pass.

## Deploy
No `.env` change needed; defaults apply. To change the limit, set `CAREER_RATE_CAPACITY` and `CAREER_REFILL_TOKENS` in the gateway env.
