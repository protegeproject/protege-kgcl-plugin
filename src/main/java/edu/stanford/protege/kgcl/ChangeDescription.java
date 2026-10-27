package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.model.IRI;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * How to show one item of a review: a one-line summary for the list, and for the detail the
 * entity's facts before and after, grouped into sections, with warnings. Plain data; the view
 * only draws it.
 */
public final class ChangeDescription {

    /** A group of facts shown together, for example all of an entity's synonyms. */
    public static final class Section {
        private final String title;
        private final EntityFacts.Kind kind;
        private final Set<IRI> properties;

        Section(String title, EntityFacts.Kind kind, Set<IRI> properties) {
            this.title = title;
            this.kind = kind;
            this.properties = Collections.unmodifiableSet(properties);
        }

        public String getTitle() {
            return title;
        }

        public EntityFacts.Kind getKind() {
            return kind;
        }

        /** The properties whose facts belong here; empty for parents and other axioms. */
        public Set<IRI> getProperties() {
            return properties;
        }

        /** The facts of an entity that belong in this section. */
        public List<EntityFacts.Fact> select(EntityFacts facts) {
            List<EntityFacts.Fact> selected = facts.getFacts(kind, null);
            if (!properties.isEmpty()) {
                selected.removeIf(f -> !properties.contains(f.getProperty()));
            }
            return selected;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Section)) {
                return false;
            }
            Section other = (Section) o;
            return kind == other.kind && properties.equals(other.properties);
        }

        @Override
        public int hashCode() {
            return Objects.hash(kind, properties);
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private final ReviewItem item;
    private final String summary;
    private final EntityFacts before;
    private final EntityFacts after;
    private final List<Section> sections;
    private final List<String> warnings;
    private final boolean described;

    ChangeDescription(ReviewItem item, String summary, EntityFacts before, EntityFacts after,
                      List<Section> sections, List<String> warnings, boolean described) {
        this.item = item;
        this.summary = summary;
        this.before = before;
        this.after = after;
        this.sections = Collections.unmodifiableList(sections);
        this.warnings = Collections.unmodifiableList(warnings);
        this.described = described;
    }

    public ReviewItem getItem() {
        return item;
    }

    /** One line for the change list. */
    public String getSummary() {
        return summary;
    }

    /** The subject's facts now, or null when there is nothing to show (a problem line). */
    public EntityFacts getBefore() {
        return before;
    }

    /** The subject's facts once the line is applied, or null when the line would change nothing. */
    public EntityFacts getAfter() {
        return after;
    }

    /** The sections to show, the ones the change type is about first. */
    public List<Section> getSections() {
        return sections;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    /**
     * False when the change type has no description of its own: then show the KGCL line and
     * the item's axioms, so that nothing is hidden.
     */
    public boolean isDescribed() {
        return described;
    }
}
