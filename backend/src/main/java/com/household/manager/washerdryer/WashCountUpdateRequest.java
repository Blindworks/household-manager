package com.household.manager.washerdryer;

/**
 * Admin settings of the wash counter.
 *
 * @param washesSinceCleaning corrected count; null keeps the current one, so that saving the
 *                            settings never overwrites a wash counted in the meantime
 */
public record WashCountUpdateRequest(int threshold, boolean pushEnabled, Integer washesSinceCleaning) {
}
