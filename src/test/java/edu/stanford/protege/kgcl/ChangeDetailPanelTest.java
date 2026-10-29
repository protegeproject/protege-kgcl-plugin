package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JViewport;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChangeDetailPanelTest {

    private final Pizza pizza = new Pizza();
    private final List<IRI> selected = new ArrayList<>();
    private final ChangeDetailPanel panel = new ChangeDetailPanel(
            new ChangeDetailHtml(IRI::getShortForm, Object::toString), new Font(Font.SANS_SERIF, Font.PLAIN, 13),
            selected::add);

    private ChangeDescription describe(String kgcl) {
        ReviewItem item = ReviewSession.open(kgcl, pizza.ontology,
                                             new StructuralReasonerFactory().createReasoner(pizza.ontology))
                                       .getItems().get(0);
        return ChangeDescriber.describe(item, pizza.ontology, IRI::getShortForm);
    }

    @Test
    void noPartMovesOrResizesWhateverTheItem() {
        panel.setSize(420, 600);
        List<String> empty = layout();
        List<String> kinds = List.of(
                "rename pizza:Margherita from 'margherita' to 'x'",
                "move pizza:American from pizza:NamedPizza to pizza:VegetarianPizza",
                "add definition '" + "a very long definition ".repeat(40) + "' to pizza:Margherita",
                "delete pizza:NamedPizza",
                "rename pizza:Pizza from 'nope' to 'pie'",
                "renam pizza:Pizza from 'pizza' to 'x'",
                "create class pizza:Hawaiian 'hawaiian'");
        for (String kgcl : kinds) {
            panel.show(describe(kgcl));
            assertEquals(empty, layout(), kgcl);
        }
        panel.clear();
        assertEquals(empty, layout());
    }

    @Test
    void anAddedSectionIsShownEachItemAndKeepsItsHeight() {
        List<String> seen = new ArrayList<>();
        JLabel label = new JLabel("Flag: no");
        panel.addSection(new ReviewDetailSection() {
            @Override
            public JComponent getComponent() {
                return label;
            }

            @Override
            public void show(ReviewItem item) {
                seen.add(item == null ? "none" : "line " + item.getLine());
                // A taller text later must not make the section taller.
                label.setText(item == null ? "Flag: no" : "<html>Flag: yes<br>a note<br>over three lines</html>");
            }
        });
        panel.setSize(420, 600);
        List<String> empty = layout();

        panel.show(describe("rename pizza:Margherita from 'margherita' to 'x'"));
        assertEquals(empty, layout());
        panel.clear();
        assertEquals(List.of("none", "line 1", "none"), seen);
        assertEquals(empty, layout());
    }

    /**
     * Lays the panel out and returns the bounds of every part down to the viewports. What scrolls
     * inside a viewport may be any height; the viewport itself may not change.
     */
    private List<String> layout() {
        List<String> bounds = new ArrayList<>();
        layout(panel, bounds, 0);
        return bounds;
    }

    private static void layout(Container container, List<String> bounds, int depth) {
        container.doLayout();
        for (Component c : container.getComponents()) {
            bounds.add(depth + " " + c.getClass().getSimpleName() + " " + c.getBounds());
            if (c instanceof Container && !(c instanceof JViewport)) {
                layout((Container) c, bounds, depth + 1);
            }
        }
    }
}
