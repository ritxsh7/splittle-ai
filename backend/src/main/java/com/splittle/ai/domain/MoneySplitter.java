package com.splittle.ai.domain;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Pure financial splitting utilities using integer minor units (moneyUnits) only.
 * Zero floating-point arithmetic is used anywhere in this class.
 */
public final class MoneySplitter {

    private static final Comparator<UUID> UUID_LEXICAL_ORDER = (a, b) -> a.toString().compareTo(b.toString());

    private record ProportionalAllocation(UUID userId, long floorMoneyUnits, BigInteger remainderNumerator) {
    }

    /**
     * Splits {@code totalMoneyUnits} equally among {@code participants}, distributing any remainder
     * one minor unit at a time in deterministic RFC 4122 lexical UUID order.
     */
    public Map<UUID, Long> splitEqually(long totalMoneyUnits, List<UUID> participants) {
        requireNonNegative(totalMoneyUnits, "totalMoneyUnits");
        if (participants == null || participants.isEmpty()) {
            throw new IllegalArgumentException("participants must not be null or empty");
        }

        Set<UUID> sortedUnique = new TreeSet<>(UUID_LEXICAL_ORDER);
        for (UUID participant : participants) {
            if (participant == null) {
                throw new IllegalArgumentException("participants must not contain null");
            }
            if (!sortedUnique.add(participant)) {
                throw new IllegalArgumentException("participants must not contain duplicates: " + participant);
            }
        }

        int count = sortedUnique.size();
        long baseShare = totalMoneyUnits / count;
        long remainder = totalMoneyUnits % count;

        Map<UUID, Long> result = new LinkedHashMap<>(count);
        long index = 0;
        for (UUID participant : sortedUnique) {
            long share = index < remainder ? baseShare + 1L : baseShare;
            result.put(participant, share);
            index++;
        }
        return Collections.unmodifiableMap(result);
    }

    /**
     * Validates and returns an immutable exact split whose individual shares sum precisely to {@code totalMoneyUnits}.
     */
    public Map<UUID, Long> splitExact(long totalMoneyUnits, Map<UUID, Long> exactShares) {
        requireNonNegative(totalMoneyUnits, "totalMoneyUnits");
        List<Map.Entry<UUID, Long>> entries = validateAndSortShareMap(exactShares, "exactShares");

        BigInteger sum = BigInteger.ZERO;
        Map<UUID, Long> result = new LinkedHashMap<>(entries.size());
        for (Map.Entry<UUID, Long> entry : entries) {
            sum = sum.add(BigInteger.valueOf(entry.getValue()));
            result.put(entry.getKey(), entry.getValue());
        }

        if (!sum.equals(BigInteger.valueOf(totalMoneyUnits))) {
            throw new IllegalArgumentException(
                    "exactShares sum (" + sum + ") does not equal totalMoneyUnits (" + totalMoneyUnits + ")");
        }
        return Collections.unmodifiableMap(result);
    }

    /**
     * Prorates {@code sharedChargeMoneyUnits} (e.g., tax or discount magnitude) proportionally to {@code baseShares}
     * using the Largest Remainder Method (Hamilton method) in exact {@link BigInteger} arithmetic.
     * Ties in remainder are broken deterministically by lexical UUID order.
     */
    public Map<UUID, Long> splitProportionally(long sharedChargeMoneyUnits, Map<UUID, Long> baseShares) {
        requireNonNegative(sharedChargeMoneyUnits, "sharedChargeMoneyUnits");
        List<Map.Entry<UUID, Long>> entries = validateAndSortShareMap(baseShares, "baseShares");

        BigInteger totalBase = BigInteger.ZERO;
        for (Map.Entry<UUID, Long> entry : entries) {
            totalBase = totalBase.add(BigInteger.valueOf(entry.getValue()));
        }
        if (totalBase.signum() <= 0) {
            throw new IllegalArgumentException("Sum of baseShares must be positive");
        }

        if (sharedChargeMoneyUnits == 0L) {
            Map<UUID, Long> zeroResult = new LinkedHashMap<>(entries.size());
            for (Map.Entry<UUID, Long> entry : entries) {
                zeroResult.put(entry.getKey(), 0L);
            }
            return Collections.unmodifiableMap(zeroResult);
        }

        BigInteger chargeBig = BigInteger.valueOf(sharedChargeMoneyUnits);
        List<ProportionalAllocation> candidates = new ArrayList<>(entries.size());
        long floorSum = 0L;

        for (Map.Entry<UUID, Long> entry : entries) {
            BigInteger numerator = chargeBig.multiply(BigInteger.valueOf(entry.getValue()));
            BigInteger[] divRem = numerator.divideAndRemainder(totalBase);
            long floor = divRem[0].longValueExact();
            floorSum += floor;
            candidates.add(new ProportionalAllocation(entry.getKey(), floor, divRem[1]));
        }

        long leftover = sharedChargeMoneyUnits - floorSum;
        List<ProportionalAllocation> ranked = new ArrayList<>(candidates);
        ranked.sort((a, b) -> {
            int remCmp = b.remainderNumerator().compareTo(a.remainderNumerator());
            if (remCmp != 0) {
                return remCmp;
            }
            return UUID_LEXICAL_ORDER.compare(a.userId(), b.userId());
        });

        Map<UUID, Long> allocated = new HashMap<>(entries.size());
        for (int i = 0; i < ranked.size(); i++) {
            ProportionalAllocation candidate = ranked.get(i);
            long finalShare = i < leftover ? candidate.floorMoneyUnits() + 1L : candidate.floorMoneyUnits();
            allocated.put(candidate.userId(), finalShare);
        }

        Map<UUID, Long> orderedResult = new LinkedHashMap<>(entries.size());
        for (Map.Entry<UUID, Long> entry : entries) {
            orderedResult.put(entry.getKey(), allocated.get(entry.getKey()));
        }
        return Collections.unmodifiableMap(orderedResult);
    }

    private static List<Map.Entry<UUID, Long>> validateAndSortShareMap(Map<UUID, Long> shares, String paramName) {
        if (shares == null || shares.isEmpty()) {
            throw new IllegalArgumentException(paramName + " must not be null or empty");
        }
        List<Map.Entry<UUID, Long>> entries = new ArrayList<>(shares.size());
        for (Map.Entry<UUID, Long> entry : shares.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                throw new IllegalArgumentException(paramName + " must not contain null keys or values");
            }
            requireNonNegative(entry.getValue(), paramName + " value for " + entry.getKey());
            entries.add(entry);
        }
        entries.sort(Map.Entry.comparingByKey(UUID_LEXICAL_ORDER));
        return entries;
    }

    private static void requireNonNegative(long value, String fieldName) {
        if (value < 0L) {
            throw new IllegalArgumentException(fieldName + " must not be negative: " + value);
        }
    }
}
