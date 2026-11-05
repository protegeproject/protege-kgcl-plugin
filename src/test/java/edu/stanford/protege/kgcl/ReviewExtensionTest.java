package edu.stanford.protege.kgcl;

import org.incenp.obofoundry.kgcl.model.Change;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JLabel;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * A T7.1-style extension, written only against the hooks: a flag column and a flag section, both
 * reading data the extension attaches to items. It changes no T6.4 class.
 */
class ReviewExtensionTest {

    static final ReviewSession.DataKey<Boolean> FLAG = new ReviewSession.DataKey<>("flag");

    /** What T7.1 might add: a Flag column and a section saying whether the line is flagged. */
    static final class FlagExtension implements ReviewExtension {
        final JLabel label = new JLabel("not flagged");

        @Override
        public void install(KgclReview review) {
            review.addColumn(new ReviewColumn() {
                @Override
                public String getName() {
                    return "Flag";
                }

                @Override
                public String getWidthSample() {
                    return "⚑";
                }

                @Override
                public Object getValue(ReviewItem item) {
                    return Boolean.TRUE.equals(review.getSession().getData(item, FLAG)) ? "⚑" : "";
                }
            });
            review.addDetailSection(new ReviewDetailSection() {
                @Override
                public JComponent getComponent() {
                    return label;
                }

                @Override
                public void show(ReviewItem item) {
                    label.setText(item != null && Boolean.TRUE.equals(review.getSession().getData(item, FLAG))
                                  ? "flagged" : "not flagged");
                }
            });
        }
    }

    /** The hook part of the view, without Protégé: the same model and detail panel the view uses. */
    static final class Hooks implements KgclReview {
        final ReviewTableModel model = new ReviewTableModel();
        final ChangeDetailPanel detail = new ChangeDetailPanel(
                new ChangeDetailHtml(IRI::getShortForm, Object::toString), new Font(Font.SANS_SERIF, Font.PLAIN, 13),
                iri -> { });
        final List<String> calls = new ArrayList<>();

        @Override
        public void open(String kgcl, String sourceName) {
            calls.add("open " + sourceName);
        }

        @Override
        public void open(List<Change> changes, String sourceName) {
            calls.add("open changes " + sourceName);
        }

        @Override
        public ReviewSession getSession() {
            return model.getSession();
        }

        @Override
        public ReviewItem getSelectedItem() {
            return null;
        }

        @Override
        public void addSelectionListener(Consumer<ReviewItem> listener) {
            calls.add("selection listener");
        }

        @Override
        public void addSessionListener(Consumer<ReviewSession> listener) {
            calls.add("session listener");
        }

        @Override
        public void addColumn(ReviewColumn column) {
            model.addColumn(column);
        }

        @Override
        public void addDetailSection(ReviewDetailSection section) {
            detail.addSection(section);
        }

        @Override
        public void addToolbarAction(Action action) {
            calls.add("action");
        }
    }

    private final Pizza pizza = new Pizza();
    private final List<ReviewExtension> registered = new ArrayList<>();

    @AfterEach
    void unregister() {
        registered.forEach(KgclReviews::unregister);
    }

    private void register(ReviewExtension extension) {
        registered.add(extension);
        KgclReviews.register(extension);
    }

    private ReviewSession open(String kgcl) {
        return ReviewSession.open(kgcl, pizza.ontology, new StructuralReasonerFactory().createReasoner(pizza.ontology));
    }

    @Test
    void anExtensionAddsAColumnAndASectionThatShowItsData() {
        Hooks hooks = new Hooks();
        FlagExtension flags = new FlagExtension();
        flags.install(hooks);
        hooks.model.setSession(open("delete pizza:American\ndelete pizza:Margherita"), IRI::getShortForm);
        ReviewSession session = hooks.getSession();

        session.putData(session.getItems().get(1), FLAG, true);
        assertEquals("Flag", hooks.model.getColumnName(5));
        assertEquals(List.of("", "⚑"), List.of(hooks.model.getValueAt(0, 5), hooks.model.getValueAt(1, 5)));
        hooks.detail.show(ChangeDescriber.describe(session.getItems().get(1), pizza.ontology, IRI::getShortForm));
        assertEquals("flagged", flags.label.getText());
        hooks.detail.clear();
        assertEquals("not flagged", flags.label.getText());
    }

    @Test
    void anExtensionIsInstalledInViewsOpenNowAndLater() {
        Hooks before = new Hooks();
        Object window = new Object();
        KgclReviews.opened(window, before);
        List<KgclReview> installed = new ArrayList<>();
        register(installed::add);
        Hooks after = new Hooks();
        Object other = new Object();
        KgclReviews.opened(other, after);

        assertEquals(List.of(before, after), installed);
        KgclReviews.closed(window, before);
        KgclReviews.closed(other, after);
    }

    @Test
    void aClosedViewGetsNoMoreExtensions() {
        Hooks hooks = new Hooks();
        Object window = new Object();
        KgclReviews.opened(window, hooks);
        KgclReviews.closed(window, hooks);
        List<KgclReview> installed = new ArrayList<>();
        register(installed::add);

        assertEquals(List.of(), installed);
    }

    @Test
    void changesAreReviewedLikeTheTextTheyWouldBeWrittenAs() {
        ReviewSession fromText = open("rename pizza:Margherita from 'margherita' to 'x'\n"
                                      + "create exact synonym 'regina' for pizza:Margherita\n"
                                      + "delete pizza:American");
        List<Change> changes = fromText.getItems().stream().map(ReviewItem::getChange).collect(Collectors.toList());

        ReviewSession fromChanges = open(ReviewSession.textOf(changes, pizza.ontology));
        assertEquals(fromText.getItems().stream().map(ReviewItem::getStatus).collect(Collectors.toList()),
                     fromChanges.getItems().stream().map(ReviewItem::getStatus).collect(Collectors.toList()));
        assertEquals(List.of(1, 2, 3),
                     fromChanges.getItems().stream().map(ReviewItem::getLine).collect(Collectors.toList()));
        assertEquals(fromText.getChangeset().getOwlChanges(), fromChanges.getChangeset().getOwlChanges());
    }

    @Test
    void aListGoesToTheWindowsOpenView() {
        Hooks hooks = new Hooks();
        Object window = new Object();
        KgclReviews.opened(window, hooks);
        KgclReviews.open(window, "delete pizza:American", "changes.kgcl");

        assertEquals(List.of("open changes.kgcl"), hooks.calls);
        KgclReviews.closed(window, hooks);
    }

    /** Protégé creates a view only when it is first shown, after the tab that holds it is added. */
    @Test
    void aListWaitsForTheWindowsNextViewOnce() {
        Object window = new Object();
        KgclReviews.open(window, "delete pizza:American", "changes.kgcl");
        Hooks elsewhere = new Hooks();
        Object other = new Object();
        KgclReviews.opened(other, elsewhere);
        Hooks first = new Hooks();
        KgclReviews.opened(window, first);
        KgclReviews.closed(window, first);
        Hooks second = new Hooks();
        KgclReviews.opened(window, second);

        assertEquals(List.of(), elsewhere.calls);
        assertEquals(List.of("open changes.kgcl"), first.calls);
        assertEquals(List.of(), second.calls);
        KgclReviews.closed(other, elsewhere);
        KgclReviews.closed(window, second);
    }

    @Test
    void aWindowWithoutAViewHasNone() {
        assertNull(KgclReviews.find(null));
        Hooks hooks = new Hooks();
        Object window = new Object();
        KgclReviews.opened(window, hooks);
        assertSame(hooks, KgclReviews.viewOf(window));
        KgclReviews.closed(window, hooks);
    }
}
