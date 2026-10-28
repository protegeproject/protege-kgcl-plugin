package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.model.IRI;

import javax.swing.table.AbstractTableModel;
import java.util.function.Function;

/**
 * The change list of the review view: one row per item. A row's summary is worked out the first
 * time the table shows it, so a long list opens at once.
 */
final class ReviewTableModel extends AbstractTableModel {

    static final int POSITION = 0;
    static final int LINE = 1;
    static final int STATUS = 2;
    static final int CHANGE = 3;
    private static final String[] COLUMNS = {"#", "Line", "Status", "Change"};

    private ReviewSession session;
    private String[] summaries = new String[0];
    private Function<IRI, String> names = IRI::toQuotedString;

    /** Shows a session's items, or none for null. Names entities with {@code names}. */
    void setSession(ReviewSession session, Function<IRI, String> names) {
        this.session = session;
        this.names = names;
        this.summaries = new String[session == null ? 0 : session.getItems().size()];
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
        return column == POSITION || column == LINE ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int row, int column) {
        ReviewItem item = getItem(row);
        switch (column) {
            case POSITION:
                return item.getPosition();
            case LINE:
                return item.getLine();
            case STATUS:
                return item.getStatus().toString();
            default:
                if (summaries[row] == null) {
                    summaries[row] = ChangeDescriber.summarize(item, session.getOntology(), names);
                }
                return summaries[row];
        }
    }
}
