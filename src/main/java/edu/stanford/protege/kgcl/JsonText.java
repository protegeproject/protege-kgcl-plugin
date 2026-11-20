package edu.stanford.protege.kgcl;

/**
 * Writes JSON string literals for propose_kgcl's answers. Hand-written, so the exact text the model
 * reads (pinned in KgclFeedbackTest) does not depend on a JSON library's formatting.
 */
final class JsonText {

    private JsonText() {
    }

    /** A JSON string literal, with quotes, backslashes and control characters escaped. */
    static String str(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) {
                        b.append(String.format("\\u%04x", (int) c));
                    } else {
                        b.append(c);
                    }
                }
            }
        }
        return b.append('"').toString();
    }
}
