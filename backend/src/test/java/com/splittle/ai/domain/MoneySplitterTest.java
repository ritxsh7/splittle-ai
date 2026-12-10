package com.splittle.ai.domain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneySplitterTest {

    private static final UUID U1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID U2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID U3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID U4 = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID U5 = UUID.fromString("80000000-0000-0000-0000-000000000005");

    private final MoneySplitter splitter = new MoneySplitter();

    @Test
    void splitEqually_100RupeesBy3_distributesRemainderDeterministicallyByUuid() {
        // Input deliberately unsorted; UUID string order is U1 < U2 < U3
        Map<UUID, Long> result = splitter.splitEqually(10_000L, List.of(U3, U1, U2));

        assertEquals(3_334L, result.get(U1));
        assertEquals(3_333L, result.get(U2));
        assertEquals(3_333L, result.get(U3));
        assertEquals(10_000L, sum(result));
        assertEquals(List.of(U1, U2, U3), new ArrayList<>(result.keySet()));
    }

    @Test
    void splitEqually_oneMinorUnitBy5_usesUnsignedLexicalUuidOrder() {
        // U5 starts with '8' (negative under signed UUID.compareTo, largest under RFC 4122 lexical order)
        Map<UUID, Long> result = splitter.splitEqually(1L, List.of(U5, U4, U2, U1, U3));

        assertEquals(1L, result.get(U1));
        assertEquals(0L, result.get(U2));
        assertEquals(0L, result.get(U3));
        assertEquals(0L, result.get(U4));
        assertEquals(0L, result.get(U5));
        assertEquals(1L, sum(result));
    }

    @Test
    void splitEqually_zeroTotal_assignsZeroToAll() {
        Map<UUID, Long> result = splitter.splitEqually(0L, List.of(U2, U1));

        assertEquals(Map.of(U1, 0L, U2, 0L), result);
    }

    @Test
    void splitEqually_rejectsNegativeEmptyDuplicateAndNullInputs() {
        assertThrows(IllegalArgumentException.class, () -> splitter.splitEqually(-1L, List.of(U1, U2)));
        assertThrows(IllegalArgumentException.class, () -> splitter.splitEqually(100L, List.of()));
        assertThrows(IllegalArgumentException.class, () -> splitter.splitEqually(100L, null));
        assertThrows(IllegalArgumentException.class, () -> splitter.splitEqually(100L, List.of(U1, U1)));

        List<UUID> withNull = new ArrayList<>();
        withNull.add(U1);
        withNull.add(null);
        assertThrows(IllegalArgumentException.class, () -> splitter.splitEqually(100L, withNull));
    }

    @Test
    void splitExact_validShares_succeedsIncludingZeroShare() {
        Map<UUID, Long> shares = new LinkedHashMap<>();
        shares.put(U1, 7_500L);
        shares.put(U2, 2_500L);
        shares.put(U3, 0L);

        Map<UUID, Long> result = splitter.splitExact(10_000L, shares);

        assertEquals(7_500L, result.get(U1));
        assertEquals(2_500L, result.get(U2));
        assertEquals(0L, result.get(U3));
    }

    @Test
    void splitExact_rejectsSumMismatchNegativeAndOverflow() {
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitExact(10_000L, Map.of(U1, 5_000L, U2, 4_999L)));
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitExact(10_000L, Map.of(U1, 10_001L, U2, -1L)));
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitExact(-100L, Map.of(U1, 0L)));
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitExact(100L, Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitExact(100L, Map.of(U1, Long.MAX_VALUE, U2, 1L)));
    }

    @Test
    void splitProportionally_largestRemainderMethod_assignsToLargestRemainder() {
        Map<UUID, Long> base = Map.of(U1, 333L, U2, 333L, U3, 334L);

        Map<UUID, Long> result = splitter.splitProportionally(100L, base);

        // Exact quotas: 33.3, 33.3, 33.4 -> U3 gets the +1 leftover
        assertEquals(33L, result.get(U1));
        assertEquals(33L, result.get(U2));
        assertEquals(34L, result.get(U3));
        assertEquals(100L, sum(result));
    }

    @Test
    void splitProportionally_largestRemainderTieBreaking_deterministicByUuidOrder() {
        // 5 units across three equal weights -> floor = 1 each, 2 leftover units, all remainders tied at 2/3
        Map<UUID, Long> base = new LinkedHashMap<>();
        base.put(U5, 500L);
        base.put(U3, 500L);
        base.put(U1, 500L);

        Map<UUID, Long> result = splitter.splitProportionally(5L, base);

        assertEquals(2L, result.get(U1));
        assertEquals(2L, result.get(U3));
        assertEquals(1L, result.get(U5));
        assertEquals(5L, sum(result));
    }

    @Test
    void splitProportionally_zeroChargeAndZeroParticipantBase_handledCleanly() {
        assertEquals(Map.of(U1, 0L, U2, 0L),
                splitter.splitProportionally(0L, Map.of(U1, 100L, U2, 200L)));

        Map<UUID, Long> withZeroBase = splitter.splitProportionally(100L, Map.of(U1, 0L, U2, 100L, U3, 300L));
        assertEquals(0L, withZeroBase.get(U1));
        assertEquals(25L, withZeroBase.get(U2));
        assertEquals(75L, withZeroBase.get(U3));
    }

    @Test
    void splitProportionally_largeValues_doesNotOverflowLongMultiplication() {
        long charge = 1_000_000_000_000L;
        Map<UUID, Long> base = Map.of(U1, 1_000_000_000_000L, U2, 2_000_000_000_000L);

        Map<UUID, Long> result = splitter.splitProportionally(charge, base);

        assertEquals(333_333_333_333L, result.get(U1));
        assertEquals(666_666_666_667L, result.get(U2));
        assertEquals(charge, sum(result));
    }

    @Test
    void splitProportionally_rejectsNegativeOrZeroTotalBase() {
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitProportionally(-1L, Map.of(U1, 100L)));
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitProportionally(100L, Map.of(U1, -50L, U2, 150L)));
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitProportionally(100L, Map.of(U1, 0L, U2, 0L)));
        assertThrows(IllegalArgumentException.class,
                () -> splitter.splitProportionally(100L, Map.of()));
    }

    private static long sum(Map<UUID, Long> shares) {
        return shares.values().stream().mapToLong(Long::longValue).sum();
    }
}
