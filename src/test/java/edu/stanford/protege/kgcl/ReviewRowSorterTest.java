package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import javax.swing.RowSorter.SortKey;
import javax.swing.SortOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReviewRowSorterTest {

    private final Pizza pizza = new Pizza();
    private final ReviewTableModel model = new ReviewTableModel();
    private final List<String> calls = new ArrayList<>();
    private final ReviewRowSorter sorter = new ReviewRowSorter(model, change -> {
        calls.add("rearrange");
        change.run();
    });

    ReviewRowSorterTest() {
        model.setSession(ReviewSession.open("delete pizza:American\ndelete pizza:Margherita", pizza.ontology,
                                            new StructuralReasonerFactory().createReasoner(pizza.ontology)),
                         IRI::getShortForm);
        sorter.addRowSorterListener(e -> calls.add(e.getType().toString()));
    }

    @Test
    void clicksCycleAscendingDescendingInputOrder() {
        sorter.toggleSortOrder(ReviewTableModel.ENTITY);
        assertEquals(List.of(new SortKey(ReviewTableModel.ENTITY, SortOrder.ASCENDING)), sorter.getSortKeys());
        sorter.toggleSortOrder(ReviewTableModel.ENTITY);
        assertEquals(List.of(new SortKey(ReviewTableModel.ENTITY, SortOrder.DESCENDING)), sorter.getSortKeys());
        assertEquals(2, model.getItem(0).getLine());
        sorter.toggleSortOrder(ReviewTableModel.ENTITY);
        assertEquals(List.of(), sorter.getSortKeys());
        assertEquals(ReviewTableModel.INPUT_ORDER, model.getSortColumn());
    }

    @Test
    void anotherColumnStartsAscending() {
        sorter.toggleSortOrder(ReviewTableModel.ENTITY);
        sorter.toggleSortOrder(ReviewTableModel.ENTITY);
        sorter.toggleSortOrder(ReviewTableModel.LINE);
        assertEquals(List.of(new SortKey(ReviewTableModel.LINE, SortOrder.ASCENDING)), sorter.getSortKeys());
    }

    @Test
    void everySortGoesThroughTheViewThenRepaintsTheHeader() {
        sorter.toggleSortOrder(ReviewTableModel.STATUS);
        assertEquals(List.of("rearrange", "SORT_ORDER_CHANGED"), calls);
    }

    @Test
    void setSortKeysUsesTheFirstKeyAndUnsortedMeansInputOrder() {
        sorter.setSortKeys(List.of(new SortKey(ReviewTableModel.TYPE, SortOrder.DESCENDING),
                                   new SortKey(ReviewTableModel.LINE, SortOrder.ASCENDING)));
        assertEquals(List.of(new SortKey(ReviewTableModel.TYPE, SortOrder.DESCENDING)), sorter.getSortKeys());
        sorter.setSortKeys(List.of(new SortKey(ReviewTableModel.TYPE, SortOrder.UNSORTED)));
        assertEquals(List.of(), sorter.getSortKeys());
        sorter.setSortKeys(null);
        assertEquals(ReviewTableModel.INPUT_ORDER, model.getSortColumn());
    }

    @Test
    void theTableRowsAreTheModelRows() {
        model.groupBy(ReviewTableModel.Grouping.STATUS);
        assertEquals(3, sorter.getViewRowCount());
        assertEquals(3, sorter.getModelRowCount());
        assertEquals(2, sorter.convertRowIndexToModel(2));
        assertEquals(2, sorter.convertRowIndexToView(2));
    }

    @Test
    void everyStatusHasAnIconOfItsOwnShape() {
        Set<String> glyphs = new HashSet<>();
        for (ReviewItem.Status status : ReviewItem.Status.values()) {
            glyphs.add(((ReviewRenderers.GlyphIcon) ReviewRenderers.STATUS_ICONS.get(status)).getGlyph());
        }
        assertEquals(ReviewItem.Status.values().length, glyphs.size());
    }
}
