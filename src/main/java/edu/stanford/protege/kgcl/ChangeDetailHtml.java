package edu.stanford.protege.kgcl;

import edu.stanford.protege.kgcl.ChangeDescription.Section;
import edu.stanford.protege.kgcl.EntityFacts.Fact;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLEntity;
import org.semanticweb.owlapi.model.OWLLiteral;
import org.semanticweb.owlapi.model.OWLObject;

import java.util.List;
import java.util.function.Function;

/**
 * The detail of a review item as HTML for a Swing text pane: a header (status, line, the KGCL as
 * written, the reason and warnings), and the before and after of each section side by side.
 * Removed facts are struck through and marked "−", added ones marked "+", so a change does not
 * rest on color alone. Entities are links whose target is their IRI.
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
        StringBuilder html = new StringBuilder("<html><body>");
        html.append("<p><b>").append(escape(glyph(item.getStatus()))).append(' ')
            .append(escape(item.getStatus().toString())).append("</b> &middot; line ").append(item.getLine())
            .append("</p>");
        html.append("<p><code>").append(escape(item.getText())).append("</code></p>");
        if (item.getReason() != null) {
            html.append("<p>").append(escape(item.getReason())).append("</p>");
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
        html.append("<tr><th></th><th align='left' width='45%'>Before</th><th align='left' width='45%'>After</th></tr>");
        if (!before.exists() || !after.exists()) {
            html.append("<tr><td></td><td valign='top'>").append(before.exists() ? "" : "<i>does not exist</i>")
                .append("</td><td valign='top'>").append(after.exists() ? "" : "<i>does not exist</i>")
                .append("</td></tr>");
        }
        for (Section section : description.getSections()) {
            List<Fact> was = section.select(before);
            List<Fact> now = section.select(after);
            html.append("<tr><td valign='top'><b>").append(escape(section.getTitle())).append("</b></td>");
            html.append("<td valign='top'>").append(facts(was, now, false)).append("</td>");
            html.append("<td valign='top'>").append(facts(now, was, true)).append("</td></tr>");
        }
        return html.append("</table></body></html>").toString();
    }

    /** The facts of one side, those missing from the other side marked as added or removed. */
    private String facts(List<Fact> side, List<Fact> other, boolean after) {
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
                html.append("<font color='").append(ADDED_COLOR).append("'>+ ").append(value(fact)).append("</font>");
            } else {
                html.append("<font color='").append(REMOVED_COLOR).append("'>− <s>").append(value(fact))
                    .append("</s></font>");
            }
        }
        return html.toString();
    }

    /** A fact's value: a quoted text with its language and synonym scope, or an entity as a link. */
    String value(Fact fact) {
        OWLObject value = fact.getValue();
        if (value instanceof OWLLiteral) {
            OWLLiteral literal = (OWLLiteral) value;
            String scope = ChangeDescriber.SYNONYM_SCOPES.get(fact.getProperty());
            return "'" + escape(literal.getLiteral()) + "'" + (literal.hasLang() ? "@" + escape(literal.getLang()) : "")
                   + (scope == null ? "" : " (" + scope + ")");
        }
        if (value instanceof IRI) {
            return link((IRI) value);
        }
        if (value instanceof OWLEntity) {
            return link(((OWLEntity) value).getIRI());
        }
        return escape(objects.apply(value));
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
