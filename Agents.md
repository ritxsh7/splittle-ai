# Splittle AI — Engineering & Agent Rules

You are working on **Splittle AI**, a fintech-grade group expense ledger and AI receipt splitting platform.

## Tech Stack
- **Backend:** Java 21 target (compiles on local JDK 23), Maven, Spring Boot 4.2.0, Spring AI 2.1.0 (`spring-ai-starter-model-google-genai`), Spring Data JPA, Flyway, PostgreSQL (Supabase).
- **Frontend:** React 19, TypeScript (strict mode), Vite, Tailwind CSS, shadcn/ui, mobile-first PWA.

## Workflow Rules (Mandatory)
1. **Plan Before Coding:** Before editing or creating files, outline the exact files you will touch, the data flow, and any trade-offs. Wait for approval.
2. **Explain Before Applying (Learning Mode):** When introducing a new pattern, Spring Boot 4 / Spring AI 2.1 idiom, or Postgres concurrency feature, explain *why* in 3 concise bullets before writing code.
3. **One Vertical Slice at a Time:** Never scaffold unrequested screens, controllers, or dependencies. Do not add third-party Maven/npm libraries without explicit approval.
4. **Test-First for Domain Logic:** For financial math, ledger invariants, idempotency, and debt simplification, write failing JUnit 5 tests first and make them pass without weakening assertions.

## Hard Engineering Invariants (NEVER VIOLATE)
- **Money Representation:** NEVER use `double`, `float`, or floating-point JSON math for currency. Always store and calculate money as integer minor units (`long` in Java, `BIGINT` in Postgres) representing paise (`₹100.00 = 10000L`).
- **Double-Entry Zero-Sum Law:** Every financial transaction MUST insert balanced rows into `ledger_entries` such that `SUM(amount_paise) == 0`. Never overwrite historical ledger rows; corrections are reversal transactions.
- **No Raw SQL From LLMs:** Natural-language spend analytics MUST use typed Spring AI tool calls mapped to Java `record` filters and parameterized repository queries. Never concatenate LLM output into SQL strings.
- **Tenant Isolation:** Every group/expense query MUST enforce `group_id` membership verified against the authenticated JWT `user_id` on the backend.
- **Layered Boundaries:** Strictly separate `controller` (HTTP DTOs & validation) -> `service` (transactions, locking, business rules) -> `domain` (pure math/algorithms, zero Spring imports) -> `repository` (persistence). Never inject repositories directly into controllers.
- **Memory & Quota Safety:** Never decode raw phone images (`BufferedImage`) in Spring Boot. Keep backend stateless (512 MB RAM target). Respect Gemini free-tier rate limits with bounded concurrency and retry backoff.
- **No Secrets in Git:** Never hardcode API keys, Supabase passwords, or JWT secrets. Use environment variables only.