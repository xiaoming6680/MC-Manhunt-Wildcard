package com.xiaoming.hunterwildcard.test;

import java.util.Map;
import java.util.Set;

/**
 * Picks the client tests of a run from {@code HW_<NAME>_TEST_ONLY=1} environment variables. Every test names the
 * variables it runs under; a run that sets any other one is meant for other tests, so a new variable needs no change in
 * the tests that do not run under it.
 */
final class TestOnly {
    private TestOnly() {
    }

    /** True when some {@code HW_*_TEST_ONLY=1} is set that is not one of {@code runsUnder}. */
    static boolean skip(String... runsUnder) {
        Set<String> mine = Set.of(runsUnder);
        for (Map.Entry<String, String> variable : System.getenv().entrySet()) {
            String name = variable.getKey();
            if (name.startsWith("HW_") && name.endsWith("_TEST_ONLY") && "1".equals(variable.getValue())
                    && !mine.contains(name)) {
                return true;
            }
        }
        return false;
    }
}
