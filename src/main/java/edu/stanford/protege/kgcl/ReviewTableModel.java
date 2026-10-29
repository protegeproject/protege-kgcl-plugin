package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.model.IRI;

import javax.swing.table.AbstractTableModel;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * The change list of the review view: one row per item, in input order or sorted by a column. A
 * row's entity name and summary are worked out the first time they are needed, so a long list
 * opens at once.
 */
final class ReviewTableModel extends AbstractTableModel {

    static final int LINE = 0;
    static final int STATUS = 1;
    static final int TYPE = 2;
    static final int ENTITY = 3;
    static final int SUMMARY = 4;
    /** The sort column for input order, which is also the order the changes would be applied in. */
    static final int INPUT_ORDER = -1;
    private static final String[] COLUMNS = {"Line", "Status", "Type", "Entity", "Summary"};
    // Worked out once per change class, not once per comparison while sorting.
    private static final Map<Class<?>, String> TYPE_NAMES = new ConcurrentHashMap<>();

    private ReviewSession session;
    // By item index, not by row.
    private String[] entityNames = new String[0];
    private String[] summaries = new String[0];
    private Function<IRI, String> names = IRI::toQuotedString;
    // The item index shown in each row.
    private int[] order = new int[0];
    private int sortColumn = INPUT_ORDER;
    private boolean ascending = true;

    /** Shows a session's items, or none for null, sorted as before. Names entities with {@code names}. */
    void setSession(ReviewSession session, Function<IRI, String> names) {
        this.session = session;
        this.names = names;
        int size = session == null ? 0 : session.getItems().size();
        this.entityNames = new String[size];
        this.summaries = new String[size];
        arrange();
    }

    ReviewSession getSession() {
        return session;
    }

    ReviewItem getItem(int row) {
        return item(order[row]);
    }

    /**
     * Sorts the rows by a column, or back to input order with {@link #INPUT_ORDER}. Rows with the
     * same value keep their input order, whichever the direction. Statuses sort in the order of
     * {@link ReviewItem.Status}, so descending puts the problems first; text ignores case.
     */
    void sortBy(int column, boolean ascending) {
        this.sortColumn = column;
        this.ascending = ascending;
        arrange();
    }

    int getSortColumn() {
        return sortColumn;
    }

    boolean isAscending() {
        return ascending;
    }

    private void arrange() {
        Integer[] indexes = new Integer[entityNames.length];
        Arrays.setAll(indexes, i -> i);
        if (sortColumn != INPUT_ORDER) {
            Comparator<Integer> byValue = comparator(sortColumn);
            // Arrays.sort is stable for objects, so equal values stay in input order.
            Arrays.sort(indexes, ascending ? byValue : byValue.reversed());
        }
        order = Arrays.stream(indexes).mapToInt(Integer::intValue).toArray();
        fireTableDataChanged();
    }

    private Comparator<Integer> comparator(int column) {
        switch (column) {
            case LINE:
                return Comparator.comparingInt(i -> item(i).getLine());
            case STATUS:
                return Comparator.comparing(i -> item(i).getStatus());
            default:
                return Comparator.comparing(i -> (String) value(i, column), String.CASE_INSENSITIVE_ORDER);
        }
    }

    private ReviewItem item(int index) {
        return session.getItems().get(index);
    }

    @Override
    public int getRowCount() {
        return order.length;
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return column == LINE ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int row, int column) {
        return value(order[row], column);
    }

    private Object value(int index, int column) {
        ReviewItem item = item(index);
        switch (column) {
            case LINE:
                return item.getLine();
            case STATUS:
                return item.getStatus().toString();
            case TYPE:
                return typeName(item);
            case ENTITY:
                if (entityNames[index] == null) {
                    entityNames[index] = item.getSubject() == null ? "" : names.apply(item.getSubject());
                }
                return entityNames[index];
            default:
                if (summaries[index] == null) {
                    summaries[index] = ChangeDescriber.summarize(item, session.getOntology(), names);
                }
                return summaries[index];
        }
    }

    /** The change type in words, for example "node rename" for NodeRename; empty for a syntax error. */
    static String typeName(ReviewItem item) {
        if (item.getChangeType() == null) {
            return "";
        }
        return TYPE_NAMES.computeIfAbsent(item.getChangeType(), type -> type.getSimpleName()
                .replaceAll("(?<=[a-z])(?=[A-Z])", " ").toLowerCase());
    }
}
