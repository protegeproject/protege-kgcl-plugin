package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import javax.swing.event.TableModelEvent;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
