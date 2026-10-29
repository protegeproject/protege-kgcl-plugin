package edu.stanford.protege.kgcl;

import edu.stanford.protege.kgcl.ChangeDescription.Section;
import edu.stanford.protege.kgcl.EntityFacts.Fact;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLAxiom;
import org.semanticweb.owlapi.model.OWLEntity;
import org.semanticweb.owlapi.model.OWLLiteral;
import org.semanticweb.owlapi.model.OWLObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The detail of a review item as HTML for a Swing text pane: a header (status, line, the KGCL as
 * written, the reason and warnings), the before and after of each section side by side, and the
 * axioms that applying the line would remove and add.
 * Removed facts are struck through and marked "−", added ones marked "+", so a change does not
 * rest on color alone. When a section swaps one text for another, only the words that differ are
 * marked: struck through before, underlined after. Parents are drawn as small trees, each parent
 * with the entity under it, so a move reads as the entity changing places. Entities are links
 * whose target is their IRI.
 *
 * It only formats a {@link ChangeDescription}; it never reads the ontology.
 */
final class ChangeDetailHtml {

    static final String ADDED_COLOR = "#2E7D32";
    static final String REMOVED_COLOR = "#C62828";

    private final Function<IRI, String> names;
    private final Function<OWLObject, String> objects;

    /**
     * @param names   How to name an entity; in Protégé, the user's chosen rendering.
     * @param objects How to write an axiom or class expression; in Protégé, its Manchester syntax.
     */
    ChangeDetailHtml(Function<IRI, String> names, Function<OWLObject, String> objects) {
        this.names = names;
        this.objects = objects;
    }

    /** Status and line, the KGCL line, and the reason or warnings if there are any. */
    String header(ChangeDescription description) {
        ReviewItem item = description.getItem();
        // Tight paragraphs, so a status, a two-line KGCL, a reason and a note fit the fixed header.
        StringBuilder html = new StringBuilder("<html><head><style>p { margin-top: 0; margin-bottom: 4px }</style>"
                                               + "</head><body>");
        html.append("<p><b>").append(escape(glyph(item.getStatus()))).append(' ')
            .append(escape(item.getStatus().toString())).append("</b> &middot; line ").append(item.getLine())
            .append("</p>");
        // Not <code>, which Swing draws smaller than the text around it.
        html.append("<p><font face='Monospaced'>").append(escape(item.getText())).append("</font></p>");
        if (item.getReason() != null) {
            html.append("<p>").append(escape(item.getReason())).append("</p>");
        }
        // A new entity is not in the hierarchy yet: say what Follow in hierarchy shows instead.
        IRI subject = item.getSubject();
        IRI follow = item.getFollow();
        if (subject != null && item.getStatus() == ReviewItem.Status.WILL_APPLY && !subject.equals(follow)) {
            html.append("<p>\u2139 ").append(escape(names.apply(subject))).append(" is new in this list; ")
                .append(follow == null ? "the hierarchy has nothing to show for it."
                                       : "the hierarchy shows " + escape(names.apply(follow))
                                         + ", the nearest existing parent.")
                .append("</p>");
        }
        for (String warning : description.getWarnings()) {
            html.append("<p>⚠ ").append(escape(warning)).append("</p>");
        }
        return html.append("</body></html>").toString();
    }

    /**
     * One table row per section: its title, the facts before, the facts after. Says so when
     * there is nothing to compare: for a problem line, or a change type with no description.
     */
    String beforeAfter(ChangeDescription description) {
        StringBuilder html = new StringBuilder("<html><body>");
        if (description.getBefore() == null) {
            html.append("<p>Nothing would change.</p>");
            return html.append("</body></html>").toString();
        }
        if (!description.isDescribed()) {
            html.append("<p>No before and after for this change type; its axioms show what it does.</p>");
        }
        EntityFacts before = description.getBefore();
        EntityFacts after = description.getAfter();
        html.append("<table width='100%' cellspacing='0' cellpadding='3'>");
        // Fixed column widths, so Before and After start at the same place for every item.
        html.append("<tr><th width='20%'></th><th align='left' width='40%'>Before</th>"
                    + "<th align='left' width='40%'>After</th></tr>");
        if (!before.exists() || !after.exists()) {
            html.append("<tr><td></td><td valign='top'>").append(before.exists() ? "" : "<i>does not exist</i>")
                .append("</td><td valign='top'>").append(after.exists() ? "" : "<i>does not exist</i>")
                .append("</td></tr>");
        }
        for (Section section : description.getSections()) {
            List<Fact> was = section.select(before);
            List<Fact> now = section.select(after);
            Map<Fact, String> texts = replacedTexts(was, now);
            String child = section.getKind() == EntityFacts.Kind.PARENT ? names.apply(before.getSubject()) : null;
            html.append("<tr><td valign='top'><b>").append(escape(section.getTitle())).append("</b></td>");
            html.append("<td valign='top'>").append(facts(was, now, false, texts, child)).append("</td>");
            html.append("<td valign='top'>").append(facts(now, was, true, texts, child)).append("</td></tr>");
        }
        return html.append("</table></body></html>").toString();
    }

    /** The axioms the line would remove, then those it would add, as the objects function writes them. */
    String axioms(ChangeDescription description) {
        ReviewItem item = description.getItem();
        StringBuilder html = new StringBuilder("<html><body>");
        if (item.getRemovedAxioms().isEmpty() && item.getAddedAxioms().isEmpty()) {
            html.append("<p>No axioms would change.</p>");
            return html.append("</body></html>").toString();
        }
        axiomList(html, "Removed", item.getRemovedAxioms(), "<font color='" + REMOVED_COLOR + "'>\u2212 <s>",
                  "</s></font>");
        axiomList(html, "Added", item.getAddedAxioms(), "<font color='" + ADDED_COLOR + "'>+ ", "</font>");
        return html.append("</body></html>").toString();
    }

    private void axiomList(StringBuilder html, String title, List<OWLAxiom> axioms, String open, String close) {
        if (axioms.isEmpty()) {
            return;
        }
        html.append("<p><b>").append(title).append(" (").append(axioms.size()).append(")</b>");
        for (OWLAxiom axiom : axioms) {
            html.append("<br>").append(open).append(escape(objects.apply(axiom))).append(close);
        }
        html.append("</p>");
    }

    /**
     * When a section loses one text and gains another (a rename, a changed definition), each
     * one's text with the words the other lacks marked; otherwise nothing.
     */
    private static Map<Fact, String> replacedTexts(List<Fact> was, List<Fact> now) {
        List<Fact> removed = new ArrayList<>(was);
        removed.removeAll(now);
        List<Fact> added = new ArrayList<>(now);
        added.removeAll(was);
        Map<Fact, String> texts = new HashMap<>();
        if (removed.size() == 1 && added.size() == 1 && removed.get(0).getValue() instanceof OWLLiteral
            && added.get(0).getValue() instanceof OWLLiteral) {
            String[] diff = wordDiff(((OWLLiteral) removed.get(0).getValue()).getLiteral(),
                                     ((OWLLiteral) added.get(0).getValue()).getLiteral());
            texts.put(removed.get(0), diff[0]);
            texts.put(added.get(0), diff[1]);
        }
        return texts;
    }

    /**
     * Two texts as HTML, the words of the first that are not in the second struck through, and
     * the words of the second that are not in the first underlined: the longest common sequence of
     * words is kept unmarked.
     */
    static String[] wordDiff(String before, String after) {
        String[] a = words(before);
        String[] b = words(after);
        // common[i][j]: the length of the longest common sequence of a[i..] and b[j..].
        int[][] common = new int[a.length + 1][b.length + 1];
        for (int i = a.length - 1; i >= 0; i--) {
            for (int j = b.length - 1; j >= 0; j--) {
                common[i][j] = a[i].equals(b[j]) ? common[i + 1][j + 1] + 1
                        : Math.max(common[i + 1][j], common[i][j + 1]);
            }
        }
        StringBuilder was = new StringBuilder();
        StringBuilder now = new StringBuilder();
        int i = 0;
        int j = 0;
        while (i < a.length || j < b.length) {
            if (i < a.length && j < b.length && a[i].equals(b[j])) {
                was.append(escape(a[i++]));
                now.append(escape(b[j++]));
            } else if (j == b.length || (i < a.length && common[i + 1][j] >= common[i][j + 1])) {
                was.append(mark(a[i++], "s"));
            } else {
                now.append(mark(b[j++], "u"));
            }
        }
        return new String[]{was.toString(), now.toString()};
    }

    // Words and the spaces between them, so that the texts come back as they were.
    private static String[] words(String text) {
        return text.isEmpty() ? new String[0] : text.split("(?<=\\s)(?=\\S)|(?<=\\S)(?=\\s)");
    }

    // Spaces are never marked, so a mark covers words only.
    private static String mark(String token, String tag) {
        return token.isBlank() ? escape(token) : "<" + tag + ">" + escape(token) + "</" + tag + ">";
    }

    /**
     * The facts of one side, those missing from the other side marked as added or removed. With a
     * child name, each fact is a parent drawn with the child under it.
     */
    private String facts(List<Fact> side, List<Fact> other, boolean after, Map<Fact, String> texts, String child) {
        if (side.isEmpty()) {
            return "<i>none</i>";
        }
        StringBuilder html = new StringBuilder();
        for (Fact fact : side) {
            if (html.length() > 0) {
                html.append("<br>");
            }
            if (other.contains(fact)) {
                html.append(value(fact));
            } else if (after) {
                html.append("<font color='").append(ADDED_COLOR).append("'>+ ")
                    .append(texts.containsKey(fact) ? literal(fact, texts.get(fact)) : value(fact)).append("</font>");
            } else if (texts.containsKey(fact)) {
                html.append("<font color='").append(REMOVED_COLOR).append("'>− ")
                    .append(literal(fact, texts.get(fact))).append("</font>");
            } else {
                html.append("<font color='").append(REMOVED_COLOR).append("'>− <s>").append(value(fact))
                    .append("</s></font>");
            }
            if (child != null) {
                html.append("<br>&nbsp;&nbsp;&nbsp;\u2514 ").append(escape(child));
            }
        }
        return html.toString();
    }

    /** A fact's value: a quoted text with its language and synonym scope, or an entity as a link. */
    String value(Fact fact) {
        OWLObject value = fact.getValue();
        if (value instanceof OWLLiteral) {
            return literal(fact, escape(((OWLLiteral) value).getLiteral()));
        }
        if (value instanceof IRI) {
            return link((IRI) value);
        }
        if (value instanceof OWLEntity) {
            return link(((OWLEntity) value).getIRI());
        }
        return escape(objects.apply(value));
    }

    /** A text fact, given its text as HTML: quoted, with its language and synonym scope. */
    private static String literal(Fact fact, String textHtml) {
        OWLLiteral literal = (OWLLiteral) fact.getValue();
        String scope = ChangeDescriber.SYNONYM_SCOPES.get(fact.getProperty());
        return "'" + textHtml + "'" + (literal.hasLang() ? "@" + escape(literal.getLang()) : "")
               + (scope == null ? "" : " (" + scope + ")");
    }

    String link(IRI iri) {
        return "<a href='" + escape(iri.toString()) + "'>" + escape(names.apply(iri)) + "</a>";
    }

    static String glyph(ReviewItem.Status status) {
        return ((ReviewRenderers.GlyphIcon) ReviewRenderers.STATUS_ICONS.get(status)).getGlyph();
    }

    static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            switch (c) {
                case '<':
                    out.append("&lt;");
                    break;
                case '>':
                    out.append("&gt;");
                    break;
                case '&':
                    out.append("&amp;");
                    break;
                case '\'':
                    out.append("&#39;");
                    break;
                case '"':
                    out.append("&quot;");
                    break;
                default:
                    out.append(c);
            }
        }
        return out.toString();
    }
}
