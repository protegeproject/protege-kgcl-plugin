package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.model.IRI;

import javax.swing.table.AbstractTableModel;
import java.util.function.Function;

/**
 * The change list of the review view: one row per item. A row's entity name and summary are worked
 * out the first time the table shows them, so a long list opens at once.
 */
final class ReviewTableModel extends AbstractTableModel {

    static final int LINE = 0;
    static final int STATUS = 1;
    static final int TYPE = 2;
    static final int ENTITY = 3;
    static final int SUMMARY = 4;
    private static final String[] COLUMNS = {"Line", "Status", "Type", "Entity", "Summary"};

    private ReviewSession session;
    private String[] entityNames = new String[0];
    private String[] summaries = new String[0];
    private Function<IRI, String> names = IRI::toQuotedString;

    /** Shows a session's items, or none for null. Names entities with {@code names}. */
    void setSession(ReviewSession session, Function<IRI, String> names) {
        this.session = session;
        this.names = names;
        int size = session == null ? 0 : session.getItems().size();
        this.entityNames = new String[size];
        this.summaries = new String[size];
        fireTableDataChanged();
    }

    ReviewSession getSession() {
        return session;
    }

    ReviewItem getItem(int row) {
        return session.getItems().get(row);
    }

    @Override
    public int getRowCount() {
        return summaries.length;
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
        ReviewItem item = getItem(row);
        switch (column) {
            case LINE:
                return item.getLine();
            case STATUS:
                return item.getStatus().toString();
            case TYPE:
                return typeName(item);
            case ENTITY:
                if (entityNames[row] == null) {
                    entityNames[row] = item.getSubject() == null ? "" : names.apply(item.getSubject());
                }
                return entityNames[row];
            default:
                if (summaries[row] == null) {
                    summaries[row] = ChangeDescriber.summarize(item, session.getOntology(), names);
                }
                return summaries[row];
        }
    }

    /** The change type in words, for example "node rename" for NodeRename; empty for a syntax error. */
    static String typeName(ReviewItem item) {
        if (item.getChangeType() == null) {
            return "";
        }
        return item.getChangeType().getSimpleName().replaceAll("(?<=[a-z])(?=[A-Z])", " ").toLowerCase();
    }
}
