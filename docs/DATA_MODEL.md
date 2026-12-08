# Splittle AI — PostgreSQL Data Model (Flyway V1)

All currency columns use `BIGINT` minor units (paise). All IDs are `UUID`.

## 1. Groups & Membership
- `groups (id UUID PK, name TEXT NOT NULL, currency CHAR(3) NOT NULL DEFAULT 'INR', created_by UUID NOT NULL, created_at TIMESTAMPTZ)`
- `group_members (group_id UUID FK, user_id UUID, display_name TEXT NOT NULL, role TEXT NOT NULL DEFAULT 'MEMBER', joined_at TIMESTAMPTZ, PRIMARY KEY (group_id, user_id))`

## 2. Immutable Double-Entry Ledger
- `transactions`:
  - `id UUID PK`
  - `group_id UUID NOT NULL FK -> groups(id)`
  - `created_by UUID NOT NULL`
  - `tx_type TEXT NOT NULL CHECK (tx_type IN ('EXPENSE', 'SETTLEMENT', 'REVERSAL'))`
  - `description TEXT NOT NULL`
  - `merchant TEXT`
  - `category TEXT NOT NULL DEFAULT 'GENERAL'`
  - `total_paise BIGINT NOT NULL CHECK (total_paise > 0)`
  - `occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - `idempotency_key TEXT NOT NULL`
  - `cached_response JSONB`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - **Constraint:** `UNIQUE (group_id, idempotency_key)`

- `ledger_entries` (Append-only; never UPDATE or DELETE):
  - `id UUID PK`
  - `transaction_id UUID NOT NULL FK -> transactions(id)`
  - `group_id UUID NOT NULL FK -> groups(id)`
  - `user_id UUID NOT NULL`
  - `entry_type TEXT NOT NULL CHECK (entry_type IN ('PAID', 'SHARE', 'SETTLEMENT_PAID', 'SETTLEMENT_RECEIVED'))`
  - `amount_paise BIGINT NOT NULL CHECK (amount_paise <> 0)`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - **Invariant (enforced in service + DB check/test):** For every `transaction_id`, `SUM(amount_paise) = 0`.
    - Example (₹100 split equally, Alice pays for Alice & Bob):
      - Alice `PAID` `+10000`
      - Alice `SHARE` `-5000`
      - Bob `SHARE` `-5000`
      - Sum = `0`. Alice net = `+5000` (owed ₹50), Bob net = `-5000` (owes ₹50).
    - Example (Bob settles ₹50 to Alice):
      - Bob `SETTLEMENT_PAID` `+5000`
      - Alice `SETTLEMENT_RECEIVED` `-5000`
      - Sum = `0`. Both nets return to `0`.

## 3. Materialized Group Balances (Optimistic Locking Target)
- `group_balances`:
  - `group_id UUID NOT NULL`
  - `user_id UUID NOT NULL`
  - `net_balance_paise BIGINT NOT NULL DEFAULT 0`
  - `version BIGINT NOT NULL DEFAULT 0` (JPA `@Version` optimistic lock)
  - `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - `PRIMARY KEY (group_id, user_id)`

## 4. Async Receipt Scan Queue (Postgres-Backed)
- `receipt_scan_jobs`:
  - `id UUID PK`
  - `group_id UUID NOT NULL FK -> groups(id)`
  - `uploaded_by UUID NOT NULL`
  - `status TEXT NOT NULL CHECK (status IN ('PENDING', 'EXTRACTING', 'READY_FOR_REVIEW', 'CONFIRMED', 'FAILED'))`
  - `image_bytes BYTEA` (cleared to NULL immediately after extraction)
  - `mime_type TEXT NOT NULL`
  - `extracted_payload JSONB` (raw structured items + math verification report)
  - `attempt_count INT NOT NULL DEFAULT 0`
  - `next_retry_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - `error_message TEXT`
  - `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`
  - `updated_at TIMESTAMPTZ NOT NULL DEFAULT now()`
- **Index:** `idx_receipt_jobs_poll ON receipt_scan_jobs (status, next_retry_at) WHERE status = 'PENDING'`