package edu.stanford.protege.kgcl;

import javax.swing.RowSorter;
import javax.swing.SortOrder;
import java.util.List;
import java.util.function.Consumer;

/**
 * Lets the table header sort a {@link ReviewTableModel}, with the usual arrows: a click on a column
 * sorts it ascending, a second click descending, a third goes back to input order. The model does
 * the sorting, since it also groups the rows, so the table's rows are the model's rows.
 */
final class ReviewRowSorter extends RowSorter<ReviewTableModel> {

    private final ReviewTableModel model;
    private final Consumer<Runnable> rearrange;

    /** @param rearrange Runs a change to the model's order, so the view can keep its selection. */
    ReviewRowSorter(ReviewTableModel model, Consumer<Runnable> rearrange) {
        this.model = model;
        this.rearrange = rearrange;
    }

    @Override
    public ReviewTableModel getModel() {
        return model;
    }

    @Override
    public void toggleSortOrder(int column) {
        int sorted = model.getSortColumn();
        boolean ascending = model.isAscending();
        if (sorted != column) {
            sort(column, true);
        } else if (ascending) {
            sort(column, false);
        } else {
            sort(ReviewTableModel.INPUT_ORDER, true);
        }
    }

    @Override
    public List<? extends SortKey> getSortKeys() {
        if (model.getSortColumn() == ReviewTableModel.INPUT_ORDER) {
            return List.of();
        }
        return List.of(new SortKey(model.getSortColumn(),
                                   model.isAscending() ? SortOrder.ASCENDING : SortOrder.DESCENDING));
    }

    /** Sorts by the first key only; none, or an unsorted one, means input order. */
    @Override
    public void setSortKeys(List<? extends SortKey> keys) {
        if (keys == null || keys.isEmpty() || keys.get(0).getSortOrder() == SortOrder.UNSORTED) {
            sort(ReviewTableModel.INPUT_ORDER, true);
        } else {
            sort(keys.get(0).getColumn(), keys.get(0).getSortOrder() == SortOrder.ASCENDING);
        }
    }

    private void sort(int column, boolean ascending) {
        rearrange.accept(() -> model.sortBy(column, ascending));
        // Repaints the header's arrows.
        fireSortOrderChanged();
    }

    @Override
    public int convertRowIndexToModel(int index) {
        return index;
    }

    @Override
    public int convertRowIndexToView(int index) {
        return index;
    }

    @Override
    public int getViewRowCount() {
        return model.getRowCount();
    }

    @Override
    public int getModelRowCount() {
        return model.getRowCount();
    }

    // The model has already arranged its rows when it tells the table of a change.

    @Override
    public void modelStructureChanged() {
    }

    @Override
    public void allRowsChanged() {
    }

    @Override
    public void rowsInserted(int firstRow, int endRow) {
    }

    @Override
    public void rowsDeleted(int firstRow, int endRow) {
    }

    @Override
    public void rowsUpdated(int firstRow, int endRow) {
    }

    @Override
    public void rowsUpdated(int firstRow, int endRow, int column) {
    }
}
