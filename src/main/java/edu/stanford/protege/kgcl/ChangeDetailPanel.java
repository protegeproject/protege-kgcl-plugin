package edu.stanford.protege.kgcl;

import org.semanticweb.owlapi.model.IRI;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.event.HyperlinkEvent;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The detail side of the review view: a header, then the before and after or the axioms, one at a
 * time in the same place. It only shows the HTML of {@link ChangeDetailHtml}.
 *
 * Nothing changes size with the item on show: the header has a fixed height of {@link #HEADER_LINES}
 * lines, the toggle row a fixed height, and both bodies share the rest. Every part scrolls inside
 * itself, with its scroll bar always there, so a longer text never moves anything around it.
 * Sections added by other code ({@link ReviewDetailSection}) go below, each at a fixed height.
 */
final class ChangeDetailPanel extends JPanel {

    static final int HEADER_LINES = 6;
    private static final String BEFORE_AFTER = "beforeAfter";
    private static final String AXIOMS = "axioms";

    private final ChangeDetailHtml html;
    private final JEditorPane header;
    private final JEditorPane beforeAfter;
    private final JEditorPane axioms;
    private final CardLayout bodyCards = new CardLayout();
    private final JPanel body = new JPanel(bodyCards);
    private final JToggleButton showBeforeAfter = new JToggleButton("Before / after", true);
    private final JToggleButton showAxioms = new JToggleButton("Axioms");
    private final JPanel sections = new JPanel();
    private final List<ReviewDetailSection> added = new ArrayList<>();
    private ReviewItem shown;

    /** @param select What to do when the user clicks an entity: in Protégé, select it. */
    ChangeDetailPanel(ChangeDetailHtml html, Font font, Consumer<IRI> select) {
        super(new BorderLayout());
        this.html = html;
        header = pane(font, select);
        beforeAfter = pane(font, select);
        axioms = pane(font, select);

        JScrollPane headerScroll = scroll(header);
        int height = header.getFontMetrics(font).getHeight() * HEADER_LINES + 12;
        headerScroll.setPreferredSize(new Dimension(0, height));
        headerScroll.setMinimumSize(new Dimension(0, height));

        // Before / after is shown first; Axioms swaps in the same place, so opening it moves nothing.
        ButtonGroup group = new ButtonGroup();
        group.add(showBeforeAfter);
        group.add(showAxioms);
        // On macOS, a segmented control, which shows which of the two is on; elsewhere ignored.
        showBeforeAfter.putClientProperty("JButton.buttonType", "segmented");
        showBeforeAfter.putClientProperty("JButton.segmentPosition", "first");
        showAxioms.putClientProperty("JButton.buttonType", "segmented");
        showAxioms.putClientProperty("JButton.segmentPosition", "last");
        showBeforeAfter.addActionListener(e -> bodyCards.show(body, BEFORE_AFTER));
        showAxioms.addActionListener(e -> bodyCards.show(body, AXIOMS));
        JPanel toggles = new JPanel();
        toggles.setLayout(new BoxLayout(toggles, BoxLayout.X_AXIS));
        toggles.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        toggles.add(showBeforeAfter);
        toggles.add(showAxioms);
        toggles.add(Box.createHorizontalGlue());

        body.add(scroll(beforeAfter), BEFORE_AFTER);
        body.add(scroll(axioms), AXIOMS);

        JPanel top = new JPanel(new BorderLayout());
        top.add(headerScroll, BorderLayout.CENTER);
        top.add(toggles, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);
        add(body, BorderLayout.CENTER);
        sections.setLayout(new BoxLayout(sections, BoxLayout.Y_AXIS));
        add(sections, BorderLayout.SOUTH);
        clear();
    }

    private static JEditorPane pane(Font font, Consumer<IRI> select) {
        JEditorPane pane = new JEditorPane("text/html", "");
        pane.setEditable(false);
        // The HTML uses the view's font rather than the HTML default.
        pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        pane.setFont(font);
        pane.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        pane.addHyperlinkListener(e -> {
            if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getDescription() != null) {
                select.accept(IRI.create(e.getDescription()));
            }
        });
        return pane;
    }

    private static JScrollPane scroll(JEditorPane pane) {
        return new JScrollPane(pane, JScrollPane.VERTICAL_SCROLLBAR_ALWAYS, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    }

    /**
     * Adds a section below the others, at the height its component prefers now, and shows it the
     * item on show.
     */
    void addSection(ReviewDetailSection section) {
        JComponent component = section.getComponent();
        int height = component.getPreferredSize().height;
        component.setMinimumSize(new Dimension(0, height));
        component.setPreferredSize(new Dimension(component.getPreferredSize().width, height));
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        component.setAlignmentX(LEFT_ALIGNMENT);
        added.add(section);
        sections.add(component);
        section.show(shown);
        revalidate();
    }

    /** Shows one item; the Before / after or Axioms choice stays as it was. */
    void show(ChangeDescription description) {
        set(header, html.header(description));
        set(beforeAfter, html.beforeAfter(description));
        set(axioms, html.axioms(description));
        showInSections(description.getItem());
    }

    /** Shows that nothing is selected. */
    void clear() {
        set(header, "<html><body><p>Select a line to see what it would do.</p></body></html>");
        set(beforeAfter, "<html><body></body></html>");
        set(axioms, "<html><body></body></html>");
        showInSections(null);
    }

    /** Shows the item on show again in the added sections, after its data changed. */
    void refreshSections() {
        showInSections(shown);
    }

    private void showInSections(ReviewItem item) {
        shown = item;
        for (ReviewDetailSection section : added) {
            section.show(item);
        }
    }

    private static void set(JEditorPane pane, String text) {
        pane.setText(text);
        pane.setCaretPosition(0);
    }
}
