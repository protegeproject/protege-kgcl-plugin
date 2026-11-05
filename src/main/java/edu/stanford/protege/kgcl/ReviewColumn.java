package edu.stanford.protege.kgcl;

import javax.swing.table.TableCellRenderer;
import java.util.Comparator;

/**
 * A column of the KGCL Review change list. The view's own columns (line, status, type, entity,
 * summary) are columns like any other; {@link KgclReview#addColumn} adds more, for example a flag
 * and a note marker for accept and reject (T7.1).
 *
 * {@link #getValue} is called while the table paints, so it must be cheap: read what the item or
 * the extension already knows, never the OWL API.
 */
public interface ReviewColumn {

    /** The header. */
    String getName();

    /** The class of the values, as {@link javax.swing.table.TableModel#getColumnClass}. */
    default Class<?> getType() {
        return String.class;
    }

    /** The value shown for an item. */
    Object getValue(ReviewItem item);

    /**
     * A text as wide as the widest value, for a fixed-width column; null for a column that
     * shares the width left over with the other such columns.
     */
    default String getWidthSample() {
        return null;
    }

    /** How to draw a value, or null for the table's default for {@link #getType}. */
    default TableCellRenderer getRenderer() {
        return null;
    }

    /**
     * The order a click on the header sorts by. By default, by value: texts ignoring case, other
     * comparable values in their natural order, and no value first.
     */
    default Comparator<ReviewItem> getComparator() {
        return (a, b) -> compareValues(getValue(a), getValue(b));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static int compareValues(Object a, Object b) {
        if (a == null || b == null) {
            return a == null ? (b == null ? 0 : -1) : 1;
        }
        if (a instanceof String && b instanceof String) {
            return String.CASE_INSENSITIVE_ORDER.compare((String) a, (String) b);
        }
        if (a instanceof Comparable && a.getClass().isInstance(b)) {
            return ((Comparable) a).compareTo(b);
        }
        return String.CASE_INSENSITIVE_ORDER.compare(a.toString(), b.toString());
    }
}
