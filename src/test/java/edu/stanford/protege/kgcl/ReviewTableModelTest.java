package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import javax.swing.event.TableModelEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReviewTableModelTest {

    private final Pizza pizza = new Pizza();
    private final ReviewTableModel model = new ReviewTableModel();

    private ReviewSession open(String kgcl) {
        return ReviewSession.open(kgcl, pizza.ontology, new StructuralReasonerFactory().createReasoner(pizza.ontology));
    }

    @Test
    void oneRowPerItemWithItsSummary() {
        model.setSession(open("rename pizza:Margherita from 'margherita' to 'queen margherita'\n"
                              + "# a comment\n"
                              + "renam pizza:Pizza from 'pizza' to 'x'"), IRI::getShortForm);

        assertEquals(2, model.getRowCount());
        assertEquals(List.of(1, "will apply", "node rename", "Margherita", "'margherita' → 'queen margherita'"),
                     row(0));
        assertEquals(List.of(3, "syntax error", "", "", "renam pizza:Pizza from 'pizza' to 'x'"), row(1));
    }

    @Test
    void aNewSessionReplacesTheRowsAndNoneClearsThem() {
        List<Integer> events = new ArrayList<>();
        model.addTableModelListener(e -> events.add(e.getType()));
        model.setSession(open("delete pizza:American\ndelete pizza:Margherita"), IRI::getShortForm);
        model.setSession(null, IRI::getShortForm);

        assertEquals(0, model.getRowCount());
        assertEquals(List.of(TableModelEvent.UPDATE, TableModelEvent.UPDATE), events);
    }

    @Test
    void aRowSummaryDoesNotScanTheOntology() {
        // The full description of a delete counts what still points to the class; the row does not need it.
        model.setSession(open("delete pizza:NamedPizza"), IRI::getShortForm);

        assertEquals("delete NamedPizza (5 axioms)", model.getValueAt(0, ReviewTableModel.SUMMARY));
        assertEquals("delete NamedPizza (5 axioms)",
                     ChangeDescriber.describe(model.getItem(0), pizza.ontology, IRI::getShortForm).getSummary());
    }

    @Test
    void theTypeIsTheChangeClassInWords() {
        model.setSession(open("obsolete pizza:American with replacement pizza:Margherita\n"
                              + "create edge pizza:American rdfs:subClassOf pizza:Pizza"), IRI::getShortForm);

        assertEquals("node obsoletion with direct replacement", model.getValueAt(0, ReviewTableModel.TYPE));
        assertEquals("edge creation", model.getValueAt(1, ReviewTableModel.TYPE));
    }

    // Lines 1, 2: will apply; 3: syntax error; 4: rejected (American is deleted on line 2); 5: nothing to do.
    private static final String MIXED = "rename pizza:Margherita from 'margherita' to 'x'\n"
                                        + "delete pizza:American\n"
                                        + "renam pizza:Pizza\n"
                                        + "create edge pizza:American rdfs:subClassOf pizza:NamedPizza\n"
                                        + "delete pizza:Unknown";

    @Test
    void rowsAreInInputOrderUntilSorted() {
        model.setSession(open(MIXED), IRI::getShortForm);

        assertEquals(ReviewTableModel.INPUT_ORDER, model.getSortColumn());
        assertEquals(List.of(1, 2, 3, 4, 5), lines());
    }

    @Test
    void sortingByEntityKeepsEqualNamesInInputOrderBothWays() {
        model.setSession(open(MIXED), IRI::getShortForm);

        model.sortBy(ReviewTableModel.ENTITY, true);
        assertEquals(List.of(3, 2, 4, 1, 5), lines());
        model.sortBy(ReviewTableModel.ENTITY, false);
        assertEquals(List.of(5, 1, 2, 4, 3), lines());
    }

    @Test
    void sortingByStatusDescendingPutsTheProblemsFirst() {
        model.setSession(open(MIXED), IRI::getShortForm);

        model.sortBy(ReviewTableModel.STATUS, false);
        assertEquals(List.of(3, 4, 5, 1, 2), lines());
        assertEquals("syntax error", model.getValueAt(0, ReviewTableModel.STATUS));
        assertEquals(3, model.getItem(0).getLine());
    }

    @Test
    void sortingByTextIgnoresCase() {
        model.setSession(open("create edge pizza:American rdfs:subClassOf pizza:NamedPizza\n"
                              + "create edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza"),
                         iri -> iri.getShortForm().equals("American") ? "zesty" : "Mild");

        model.sortBy(ReviewTableModel.ENTITY, true);
        assertEquals(List.of(2, 1), lines());
    }

    @Test
    void sortingByLineAndBackToInputOrder() {
        model.setSession(open(MIXED), IRI::getShortForm);

        model.sortBy(ReviewTableModel.LINE, false);
        assertEquals(List.of(5, 4, 3, 2, 1), lines());
        model.sortBy(ReviewTableModel.INPUT_ORDER, true);
        assertEquals(List.of(1, 2, 3, 4, 5), lines());
    }

    @Test
    void aNewSessionKeepsTheSort() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.sortBy(ReviewTableModel.STATUS, false);
        List<Integer> events = new ArrayList<>();
        model.addTableModelListener(e -> events.add(e.getType()));

        model.setSession(open(MIXED), IRI::getShortForm);
        assertEquals(List.of(3, 4, 5, 1, 2), lines());
        assertEquals(List.of(TableModelEvent.UPDATE), events);
    }

    @Test
    void theStatusFilterShowsOnlyThoseStatuses() {
        model.setSession(open(MIXED), IRI::getShortForm);

        model.showStatuses(List.of(ReviewItem.Status.REJECTED, ReviewItem.Status.SYNTAX_ERROR));
        assertEquals(List.of(3, 4), lines());
        assertEquals(4, model.getItem(1).getLine());
        model.showStatuses(List.of());
        assertEquals(List.of(), lines());
        model.showStatuses(List.of(ReviewItem.Status.values()));
        assertEquals(List.of(1, 2, 3, 4, 5), lines());
    }

    @Test
    void searchMatchesTheKgclTextIgnoringCase() {
        model.setSession(open(MIXED), IRI::getShortForm);

        model.search("AMERICAN");
        assertEquals(List.of(2, 4), lines());
        model.search("renam");
        assertEquals(List.of(1, 3), lines());
        model.search("  ");
        assertEquals(List.of(1, 2, 3, 4, 5), lines());
    }

    @Test
    void everyWordOfTheSearchMustMatch() {
        model.setSession(open(MIXED), IRI::getShortForm);

        model.search(" delete   american ");
        assertEquals(List.of(2), lines());
    }

    @Test
    void searchMatchesEntityNamesAndIris() {
        model.setSession(open(MIXED), iri -> iri.getShortForm().equals("Margherita") ? "Queen" : "other");

        model.search("queen");
        assertEquals(List.of(1), lines());
        model.search("#margherita");
        assertEquals(List.of(1), lines());
    }

    @Test
    void searchMatchesOboIdsWithUnderscoreOrColon() {
        // The text has the full IRI only, so the colon form matches the ID worked out from it.
        model.setSession(open("create class <http://purl.obolibrary.org/obo/GO_0008150> 'process'\n"
                              + "delete pizza:Margherita"), IRI::getShortForm);

        model.search("go:0008150");
        assertEquals(List.of(1), lines());
        model.search("GO_0008150");
        assertEquals(List.of(1), lines());
    }

    @Test
    void filterSearchAndSortWorkTogetherAndOutliveANewSession() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.showStatuses(List.of(ReviewItem.Status.WILL_APPLY, ReviewItem.Status.REJECTED));
        model.search("pizza:");
        model.sortBy(ReviewTableModel.LINE, false);
        assertEquals(List.of(4, 2, 1), lines());

        model.setSession(open(MIXED), IRI::getShortForm);
        assertEquals(List.of(4, 2, 1), lines());
    }

    @Test
    void groupingByStatusPutsAHeaderWithItsCountBeforeEachGroup() {
        model.setSession(open(MIXED), IRI::getShortForm);

        model.groupBy(ReviewTableModel.Grouping.STATUS);
        assertEquals(List.of("will apply (2)", 1, 2, "syntax error (1)", 3, "rejected (1)", 4,
                             "nothing to do (1)", 5), rows());
        assertNull(model.getItem(0));
        assertNull(model.getValueAt(0, ReviewTableModel.LINE));
        assertEquals(1, model.getItem(1).getLine());
    }

    @Test
    void groupsComeInTheOrderOfTheirFirstItemInTheSort() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.groupBy(ReviewTableModel.Grouping.STATUS);

        model.sortBy(ReviewTableModel.STATUS, false);
        assertEquals(List.of("syntax error (1)", 3, "rejected (1)", 4, "nothing to do (1)", 5,
                             "will apply (2)", 1, 2), rows());
        model.sortBy(ReviewTableModel.LINE, false);
        assertEquals(List.of("nothing to do (1)", 5, "rejected (1)", 4, "syntax error (1)", 3,
                             "will apply (2)", 2, 1), rows());
    }

    @Test
    void groupingByTypeOrEntityNamesTheGroupsWithoutAType() {
        model.setSession(open(MIXED), IRI::getShortForm);

        model.groupBy(ReviewTableModel.Grouping.TYPE);
        assertEquals(List.of("node rename (1)", 1, "node deletion (2)", 2, 5, "(syntax error) (1)", 3,
                             "edge creation (1)", 4), rows());
        model.groupBy(ReviewTableModel.Grouping.ENTITY);
        assertEquals(List.of("Margherita (1)", 1, "American (2)", 2, 4, "(no entity) (1)", 3,
                             "Unknown (1)", 5), rows());
    }

    @Test
    void entitiesWithTheSameNameAreSeparateGroups() {
        model.setSession(open(MIXED), iri -> "Same");

        model.groupBy(ReviewTableModel.Grouping.ENTITY);
        assertEquals(List.of("Same (1)", 1, "Same (2)", 2, 4, "(no entity) (1)", 3, "Same (1)", 5), rows());
    }

    @Test
    void aCollapsedGroupKeepsItsHeaderAndCount() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.groupBy(ReviewTableModel.Grouping.STATUS);

        model.toggleCollapsed(0);
        assertTrue(model.isCollapsed(0));
        assertEquals(List.of("will apply (2)", "syntax error (1)", 3, "rejected (1)", 4, "nothing to do (1)", 5),
                     rows());
        model.toggleCollapsed(0);
        assertFalse(model.isCollapsed(0));
        assertEquals(9, model.getRowCount());
    }

    @Test
    void aGroupStaysCollapsedInANewSessionButNotInAnotherGrouping() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.groupBy(ReviewTableModel.Grouping.STATUS);
        model.toggleCollapsed(0);

        model.setSession(open(MIXED), IRI::getShortForm);
        assertTrue(model.isCollapsed(0));
        model.groupBy(ReviewTableModel.Grouping.STATUS);
        assertFalse(model.isCollapsed(0));
    }

    @Test
    void groupSizesCountOnlyWhatPassesTheFilterAndSearch() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.groupBy(ReviewTableModel.Grouping.ENTITY);

        model.search("delete");
        assertEquals(List.of("American (1)", 2, "Unknown (1)", 5), rows());
        model.showStatuses(List.of(ReviewItem.Status.WILL_APPLY));
        assertEquals(List.of("American (1)", 2), rows());
        model.groupBy(ReviewTableModel.Grouping.NONE);
        assertEquals(List.of(2), rows());
    }

    @Test
    void onlyAHeaderRowHasAGroup() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.groupBy(ReviewTableModel.Grouping.STATUS);

        assertThrows(IllegalArgumentException.class, () -> model.getGroupLabel(1));
    }

    @Test
    void rowOfFindsAnItemOrMinusOneWhenItIsHidden() {
        model.setSession(open(MIXED), IRI::getShortForm);
        ReviewItem rejected = model.getItem(3);
        model.groupBy(ReviewTableModel.Grouping.STATUS);

        assertEquals(6, model.rowOf(rejected));
        model.toggleCollapsed(5);
        assertEquals(-1, model.rowOf(rejected));
        model.groupBy(ReviewTableModel.Grouping.NONE);
        model.search("margherita");
        assertEquals(-1, model.rowOf(rejected));
    }

    @Test
    void stepGoesThroughTheItemRowsSkippingHeaders() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.groupBy(ReviewTableModel.Grouping.STATUS);
        // will apply (2), 1, 2, syntax error (1), 3, rejected (1), 4, nothing to do (1), 5

        assertEquals(1, model.stepFrom(-1, 1));
        assertEquals(2, model.stepFrom(1, 1));
        assertEquals(4, model.stepFrom(2, 1));
        assertEquals(2, model.stepFrom(4, -1));
        assertEquals(-1, model.stepFrom(1, -1));
        assertEquals(8, model.stepFrom(-1, -1));
        assertEquals(-1, model.stepFrom(8, 1));
        // From a header, to the first item below or above it.
        assertEquals(4, model.stepFrom(3, 1));
        assertEquals(2, model.stepFrom(3, -1));
    }

    @Test
    void stepSkipsCollapsedGroups() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.groupBy(ReviewTableModel.Grouping.STATUS);
        model.toggleCollapsed(3);

        assertEquals(List.of("will apply (2)", 1, 2, "syntax error (1)", "rejected (1)", 4, "nothing to do (1)", 5),
                     rows());
        assertEquals(5, model.stepFrom(2, 1));
    }

    @Test
    void itemNumbersCountOnlyItemRows() {
        model.setSession(open(MIXED), IRI::getShortForm);
        model.groupBy(ReviewTableModel.Grouping.STATUS);

        assertEquals(5, model.getItemCount());
        assertEquals(0, model.itemNumber(0));
        assertEquals(1, model.itemNumber(1));
        assertEquals(3, model.itemNumber(4));
        assertEquals(5, model.itemNumber(8));
        model.toggleCollapsed(0);
        assertEquals(3, model.getItemCount());
        assertEquals(1, model.itemNumber(2));
    }

    @Test
    void stepInAnEmptyListFindsNothing() {
        model.setSession(null, IRI::getShortForm);

        assertEquals(-1, model.stepFrom(-1, 1));
        assertEquals(0, model.getItemCount());
    }

    @Test
    void theViewsOwnColumnsAreReviewColumns() {
        assertEquals(List.of("Line", "Status", "Type", "Entity", "Summary"),
                     model.getColumns().stream().map(ReviewColumn::getName).collect(Collectors.toList()));
        assertEquals("888,888", model.getColumns().get(ReviewTableModel.LINE).getWidthSample());
        assertNull(model.getColumns().get(ReviewTableModel.SUMMARY).getWidthSample());
    }

    @Test
    void anAddedColumnShowsItsValuesAndSorts() {
        model.setSession(open(MIXED), IRI::getShortForm);
        List<Integer> events = new ArrayList<>();
        model.addTableModelListener(e -> events.add(e.getFirstRow()));
        // Flags the even lines, as T7.1's flag column might.
        model.addColumn(new ReviewColumn() {
            @Override
            public String getName() {
                return "Flag";
            }

            @Override
            public Class<?> getType() {
                return Boolean.class;
            }

            @Override
            public Object getValue(ReviewItem item) {
                return item.getLine() % 2 == 0;
            }
        });

        assertEquals(List.of(TableModelEvent.HEADER_ROW), events);
        assertEquals(6, model.getColumnCount());
        assertEquals("Flag", model.getColumnName(5));
        assertEquals(Boolean.class, model.getColumnClass(5));
        assertEquals(List.of(false, true, false, true, false),
                     IntStream.range(0, 5).mapToObj(r -> model.getValueAt(r, 5)).collect(Collectors.toList()));
        model.sortBy(5, true);
        assertEquals(List.of(1, 3, 5, 2, 4), lines());
    }

    @Test
    void valuesCompareAsTextIgnoringCaseOrNaturallyWithNoValueFirst() {
        assertTrue(ReviewColumn.compareValues("apple", "Banana") < 0);
        assertTrue(ReviewColumn.compareValues(2, 10) < 0);
        assertTrue(ReviewColumn.compareValues(null, "a") < 0);
        assertEquals(0, ReviewColumn.compareValues(null, null));
        assertTrue(ReviewColumn.compareValues(true, false) > 0);
    }

    /** Each row as its line, or a header as "label (size)". */
    private List<Object> rows() {
        List<Object> rows = new ArrayList<>();
        for (int row = 0; row < model.getRowCount(); row++) {
            rows.add(model.isGroupHeader(row) ? model.getGroupLabel(row) + " (" + model.getGroupSize(row) + ")"
                                              : model.getValueAt(row, ReviewTableModel.LINE));
        }
        return rows;
    }

    private List<Integer> lines() {
        List<Integer> lines = new ArrayList<>();
        for (int row = 0; row < model.getRowCount(); row++) {
            lines.add((Integer) model.getValueAt(row, ReviewTableModel.LINE));
        }
        return lines;
    }

    private List<Object> row(int row) {
        List<Object> values = new ArrayList<>();
        for (int column = 0; column < model.getColumnCount(); column++) {
            values.add(model.getValueAt(row, column));
        }
        return values;
    }
}
