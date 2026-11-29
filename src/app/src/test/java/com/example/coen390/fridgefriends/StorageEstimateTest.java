package com.example.coen390.fridgefriends;

import com.example.coen390.fridgefriends.model.StorageEstimate;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class StorageEstimateTest {
    @Test
    public void supportedCategoriesReturnReferencedDurations() {
        assertDuration("Raw ground meat", 1, 2);
        assertDuration("Whole raw chicken or turkey", 2, 3);
        assertDuration("Hard-cooked eggs", 7, 7);
        assertEquals(3, StorageEstimate.values().length);
    }

    @Test
    public void lookupAcceptsCaseAndWhitespaceVariation() {
        assertDuration("  RAW GROUND MEAT  ", 1, 2);
    }

    @Test
    public void broadLegacyAndMissingCategoriesHaveNoEstimate() {
        assertNull(StorageEstimate.forCategory("Meat & Seafood"));
        assertNull(StorageEstimate.forCategory("Other"));
        assertNull(StorageEstimate.forCategory("Apples"));
        assertNull(StorageEstimate.forCategory(""));
        assertNull(StorageEstimate.forCategory(null));
    }

    private static void assertDuration(String category, int minDays, int maxDays) {
        StorageEstimate estimate = StorageEstimate.forCategory(category);
        assertNotNull(category, estimate);
        assertEquals(minDays, estimate.getMinDays());
        assertEquals(maxDays, estimate.getMaxDays());
    }
}
