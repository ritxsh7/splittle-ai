# Splittle AI — Product Requirements Document (v1)

## Problem
Roommates and friend groups waste time manually splitting itemized bills, taxes, and discounts from crumpled receipts—while sloppy expense apps suffer from duplicate charges, rounding drift, and un-auditable balances.

## Target Users
College students and early-career professionals sharing flats, meals, trips, and subscriptions—primarily using their phones.

## Core v1 Features
1. **Groups & Members:** Create groups (single currency, default INR), add/join group members.
2. **Double-Entry Expense & Settlement Ledger:**
   - Record expenses with Equal, Exact, or Itemized splits.
   - Record settlements between members.
   - Idempotent writes (retrying a flaky mobile request never creates a duplicate charge).
3. **Debt Simplification:** Collapse pairwise group IOUs into the minimum number of settlement transfers.
4. **Async AI Receipt Scanner (Human-in-the-Loop):**
   - Phone/web client compresses receipt photo to <= 400 KB and uploads it.
   - Backend runs an async extraction job via Gemini Vision -> deterministic Java math verifier checks line items vs. subtotal/tax/discount/grand total -> flags any discrepancy -> user confirms/edits items and assigns people -> commits to ledger.
5. **Safe Natural-Language Spend Q&A:**
   - Ask questions scoped to a group ("How much did I spend on food in October?", "Who paid the most for groceries?") backed by deterministic SQL aggregations, never LLM arithmetic.

## Explicitly Out of Scope (v1)
- Real UPI / bank payment execution (ledger tracking only).
- Multi-currency FX conversion.
- Permanent receipt image storage (compressed bytes are deleted immediately after extraction).
- Native app-store publishing (ship mobile-first PWA in v1; Capacitor Android APK in v1.5).