package com.archfactory.ai;

public final class TokenEstimates {

    private TokenEstimates() {
    }

    /** Character-length estimate used only when a provider omits usage counts. */
    public static int of(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return Math.max(1, (text.length() + 3) / 4);
    }
}
