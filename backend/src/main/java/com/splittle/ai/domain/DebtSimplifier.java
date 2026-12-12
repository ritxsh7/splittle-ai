package com.splittle.ai.domain;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;

/**
 * Collapses group net balances into minimal settlement transfers using a deterministic
 * greedy max-creditor / max-debtor two-heap algorithm.
 */
public final class DebtSimplifier {

    private static final Comparator<BalanceNode> HEAP_ORDER = (a, b) -> {
        int amountCmp = b.amount().compareTo(a.amount());
        if (amountCmp != 0) {
            return amountCmp;
        }
        return a.userId().toString().compareTo(b.userId().toString());
    };

    private record BalanceNode(UUID userId, BigInteger amount) {
    }

    /**
     * Simplifies a zero-sum map of {@code userId -> netBalanceMoneyUnits} into at most {@code N - 1}
     * positive {@link Transfer} instructions. Positive balances are owed money (creditors);
     * negative balances owe money (debtors).
     */
    public List<Transfer> simplify(Map<UUID, Long> netBalances) {
        if (netBalances == null) {
            throw new IllegalArgumentException("netBalances must not be null");
        }

        BigInteger sum = BigInteger.ZERO;
        PriorityQueue<BalanceNode> creditors = new PriorityQueue<>(HEAP_ORDER);
        PriorityQueue<BalanceNode> debtors = new PriorityQueue<>(HEAP_ORDER);

        for (Map.Entry<UUID, Long> entry : netBalances.entrySet()) {
            UUID userId = entry.getKey();
            Long balance = entry.getValue();
            if (userId == null || balance == null) {
                throw new IllegalArgumentException("netBalances must not contain null keys or values");
            }
            BigInteger bigBalance = BigInteger.valueOf(balance);
            sum = sum.add(bigBalance);

            int sign = bigBalance.signum();
            if (sign > 0) {
                creditors.add(new BalanceNode(userId, bigBalance));
            } else if (sign < 0) {
                debtors.add(new BalanceNode(userId, bigBalance.negate()));
            }
        }

        if (sum.signum() != 0) {
            throw new IllegalArgumentException("netBalances must sum to 0, but summed to: " + sum);
        }

        List<Transfer> transfers = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            BalanceNode creditor = creditors.poll();
            BalanceNode debtor = debtors.poll();

            BigInteger settled = creditor.amount().min(debtor.amount());
            transfers.add(new Transfer(debtor.userId(), creditor.userId(), settled.longValueExact()));

            BigInteger creditorRemaining = creditor.amount().subtract(settled);
            if (creditorRemaining.signum() > 0) {
                creditors.add(new BalanceNode(creditor.userId(), creditorRemaining));
            }

            BigInteger debtorRemaining = debtor.amount().subtract(settled);
            if (debtorRemaining.signum() > 0) {
                debtors.add(new BalanceNode(debtor.userId(), debtorRemaining));
            }
        }

        return List.copyOf(transfers);
    }
}
