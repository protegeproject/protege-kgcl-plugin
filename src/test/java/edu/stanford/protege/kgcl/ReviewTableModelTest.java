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
        assertEquals(List.of(1, 1, "will apply", "'margherita' → 'queen margherita'"), row(0));
        assertEquals(List.of(2, 3, "syntax error", "renam pizza:Pizza from 'pizza' to 'x'"), row(1));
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

        assertEquals("delete NamedPizza (5 axioms)", model.getValueAt(0, ReviewTableModel.CHANGE));
        assertEquals("delete NamedPizza (5 axioms)",
                     ChangeDescriber.describe(model.getItem(0), pizza.ontology, IRI::getShortForm).getSummary());
    }

    private List<Object> row(int row) {
        List<Object> values = new ArrayList<>();
        for (int column = 0; column < model.getColumnCount(); column++) {
            values.add(model.getValueAt(row, column));
        }
        return values;
    }
}
