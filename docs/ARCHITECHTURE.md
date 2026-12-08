# Splittle AI — System Architecture

## Runtime & Version Baseline
- **Java / Spring Boot:** Spring Boot `4.2.0` (supports Java 17–27; compile target Java 21 locally on JDK 23, deploy on Java 25 LTS container with `-XX:MaxRAMPercentage=75.0`).
- **AI Framework:** Spring AI `2.1.0` GA (`spring-ai-starter-model-google-genai`) using Google AI Studio free-tier API key.
  - Multimodal Receipt Extraction: `gemini-4-hydrogen` (or `gemini-3.8-flash` fallback).
  - Analytics Tool Routing & Categorization: `gemini-3.5-flash-lite` (higher free-tier RPM).
- **Database:** Supabase PostgreSQL via Supavisor Transaction Pooler (port `6543`, `prepareThreshold=0`, HikariCP `maximum-pool-size=5`). Flyway runs migrations cleanly at startup.
- **Auth:** Supabase Auth JWTs verified via Spring Security OAuth2 Resource Server (`Authorization: Bearer <token>`). Local dev profile may include a mock JWT/header filter behind `@Profile("dev")` only.

## Core Algorithms (Pure Java Domain Package — Zero Spring Dependencies)
1. **MoneySplitter (`domain/MoneySplitter.java`):**
   - `splitEqually(long totalPaise, List<UUID> sortedParticipants)`: floor division + distribute `+1` paisa to first `R` participants in deterministic UUID sort order.
   - `splitProportionally(long sharedChargePaise, Map<UUID, Long> baseShares)`: Largest Remainder Method (Hamilton method) for prorating taxes and discounts without losing a single paisa.
2. **DebtSimplifier (`domain/DebtSimplifier.java`):**
   - Greedy two-heap (max-creditor / max-debtor) algorithm collapsing net balances into at most `N - 1` transfers, proving total net flow is preserved.
3. **ReceiptMathVerifier (`domain/ReceiptMathVerifier.java`):**
   - Validates `SUM(lineItems) == subtotalPaise` and `subtotalPaise + taxPaise - discountPaise == grandTotalPaise`, returning typed discrepancy warnings if mismatched.

## Async Receipt Pipeline (Crash-Safe, Zero Extra Queue Infra)
1. Frontend compresses receipt photo in-browser (`<= 400 KB`, max width 1600px) and POSTs multipart to `POST /api/groups/{groupId}/receipt-scans`.
2. Backend validates size (`<= 2 MB`), inserts `PENDING` row into `receipt_scan_jobs`, returns `202 Accepted` with `{ jobId }`.
3. Bounded worker pool (max 2 concurrent workers) claims jobs via `SELECT ... FOR UPDATE SKIP LOCKED` with a token-bucket rate limiter protecting Gemini RPM.
4. Worker calls Gemini Vision -> parses into strict Java `record` -> runs `ReceiptMathVerifier` -> clears `image_bytes = NULL` -> marks `READY_FOR_REVIEW`. On HTTP `429`, increments `attempt_count` and sets exponential `next_retry_at`.
5. Frontend subscribes to `GET /api/groups/{groupId}/receipt-scans/{jobId}/events` (SSE) or polls until `READY_FOR_REVIEW`, lets user fix/assign items, and submits to `POST /api/groups/{groupId}/expenses` with an `Idempotency-Key` header.

## Safe Spend Analytics (Zero Raw SQL)
- `POST /api/groups/{groupId}/analytics/ask` accepts `{ "question": "..." }`.
- Spring AI invokes typed Java `@Tool` methods backed by parameterized Spring Data JPA queries that inject the authenticated `groupId` and `userId` from `SecurityContext`—never from LLM output.