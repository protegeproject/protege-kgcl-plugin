package edu.stanford.protege.kgcl;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits KGCL text into its changes' lines, so each can be parsed on its own: then every change
 * knows its line, and a syntax error on one line does not stop the others from being read.
 * A change ends at a line break, except one inside a quoted text (KGCL-Java accepts a text that
 * spans lines). A {@code #} starts a comment, but not inside a text or an IRI.
 */
final class KgclLines {

    /** Text that holds at most one change, and the 1-based line of the input it starts on. */
    static final class Line {
        final int number;
        final String text;

        Line(int number, String text) {
            this.number = number;
            this.text = text;
        }
    }

    private KgclLines() {
    }

    static List<Line> split(String text) {
        List<Line> lines = new ArrayList<>();
        int start = 0;
        int number = 1;
        int breaks = 0;
        char quote = 0;
        boolean iri = false;
        boolean comment = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\' && i + 1 < text.length()) {
                    i++;
                    if (text.charAt(i) == '\n') {
                        breaks++;
                    }
                } else if (c == quote) {
                    quote = 0;
                } else if (c == '\n') {
                    breaks++;
                }
            } else if (c == '\n') {
                lines.add(new Line(number, text.substring(start, i)));
                start = i + 1;
                number += breaks + 1;
                breaks = 0;
                iri = false;
                comment = false;
            } else if (comment) {
                continue;
            } else if (iri) {
                iri = c != '>' && !Character.isWhitespace(c);
            } else if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '<') {
                iri = true;
            } else if (c == '#') {
                comment = true;
            }
        }
        if (quote != 0) {
            // A quote that is never closed: read the rest line by line, so only its line fails.
            for (String rest : text.substring(start).split("\n", -1)) {
                lines.add(new Line(number++, rest));
            }
        } else if (start < text.length()) {
            lines.add(new Line(number, text.substring(start)));
        }
        return lines;
    }
}
