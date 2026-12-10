package com.splittle.ai.domain;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DebtSimplifierTest {

    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID D = UUID.fromString("00000000-0000-0000-0000-000000000004");

    private final DebtSimplifier simplifier = new DebtSimplifier();

    @Test
    void simplify_rejectsNonZeroSumAndOverflowingBalances() {
        assertThrows(IllegalArgumentException.class,
                () -> simplifier.simplify(Map.of(A, 100L, B, -99L)));
        assertThrows(IllegalArgumentException.class,
                () -> simplifier.simplify(Map.of(A, Long.MAX_VALUE, B, Long.MAX_VALUE)));
        assertThrows(IllegalArgumentException.class,
                () -> simplifier.simplify(null));
    }

    @Test
    void simplify_circularDebts_cancelToZeroTransfers() {
        // A owes B 5000, B owes C 5000, C owes A 5000 -> net balances are all 0
        Map<UUID, Long> netBalances = new HashMap<>();
        applyIou(netBalances, A, B, 5_000L);
        applyIou(netBalances, B, C, 5_000L);
        applyIou(netBalances, C, A, 5_000L);

        List<Transfer> transfers = simplifier.simplify(netBalances);

        assertTrue(transfers.isEmpty());
    }

    @Test
    void simplify_partialCircularDebt_collapsesToMinimalTransfers() {
        // A owes B 5000, B owes C 3000, C owes A 2000 -> net: A=-3000, B=+2000, C=+1000
        Map<UUID, Long> netBalances = new HashMap<>();
        applyIou(netBalances, A, B, 5_000L);
        applyIou(netBalances, B, C, 3_000L);
        applyIou(netBalances, C, A, 2_000L);

        List<Transfer> transfers = simplifier.simplify(netBalances);

        assertEquals(List.of(
                new Transfer(A, B, 2_000L),
                new Transfer(A, C, 1_000L)
        ), transfers);
        assertSettlesExactBalances(netBalances, transfers);
    }

    @Test
    void simplify_multiPartyComplexBalances_atMostNMinusOneTransfersAndPreservesNetFlow() {
        Map<UUID, Long> netBalances = Map.of(
                A, 12_000L,
                B, -5_000L,
                C, -4_500L,
                D, -2_500L
        );

        List<Transfer> transfers = simplifier.simplify(netBalances);

        assertTrue(transfers.size() <= netBalances.size() - 1);
        assertSettlesExactBalances(netBalances, transfers);
    }

    @Test
    void simplify_tiedAmounts_breaksTiesDeterministicallyByUuid() {
        Map<UUID, Long> netBalances = Map.of(
                D, 500L,
                B, 500L,
                C, -500L,
                A, -500L
        );

        List<Transfer> transfers = simplifier.simplify(netBalances);

        assertEquals(List.of(
                new Transfer(A, B, 500L),
                new Transfer(C, D, 500L)
        ), transfers);
        assertSettlesExactBalances(netBalances, transfers);
    }

    @Test
    void simplify_emptyBalances_returnsEmptyTransfers() {
        assertTrue(simplifier.simplify(Map.of()).isEmpty());
    }

    private static void applyIou(Map<UUID, Long> balances, UUID debtor, UUID creditor, long amount) {
        balances.merge(debtor, -amount, Long::sum);
        balances.merge(creditor, amount, Long::sum);
    }

    private static void assertSettlesExactBalances(Map<UUID, Long> initialBalances, List<Transfer> transfers) {
        Map<UUID, Long> remaining = new HashMap<>(initialBalances);
        for (Transfer transfer : transfers) {
            assertTrue(transfer.amountMoneyUnits() > 0L);
            remaining.merge(transfer.from(), transfer.amountMoneyUnits(), Long::sum);
            remaining.merge(transfer.to(), -transfer.amountMoneyUnits(), Long::sum);
        }
        for (Long balance : remaining.values()) {
            assertEquals(0L, balance);
        }
    }
}
