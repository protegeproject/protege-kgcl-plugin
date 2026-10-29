package edu.stanford.protege.kgcl;

import org.protege.editor.owl.model.OWLModelManager;
import org.protege.editor.owl.ui.view.AbstractOWLViewComponent;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.model.OWLEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;

/**
 * KGCL Review: opens a change list and shows what each line would do to the active ontology,
 * without applying anything until Apply all. The preview runs in the background.
 *
 * Nothing in the toolbar changes size: its three rows have fixed heights, the counts, the source
 * name, the search field and the grouping fixed widths, and the progress bar, Re-check and an empty
 * space share one slot.
 *
 * The list can be sorted by a click on a column header, filtered by status with the counts' check
 * boxes, searched, and grouped; a click on a group header collapses or expands the group.
 */
public class KgclReviewView extends AbstractOWLViewComponent {

    private static final Logger logger = LoggerFactory.getLogger(KgclReviewView.class);
    private static final String IDLE = "idle";
    private static final String WORKING = "working";
    private static final String OUT_OF_DATE = "outOfDate";

    private static final String[] GROUPINGS = {"None", "Type", "Status", "Entity"};

    private final ReviewTableModel model = new ReviewTableModel();
    private final TableCellRenderer groupHeader = new ReviewRenderers.GroupHeaderRenderer();
    private final JTable table = new JTable(model) {
        @Override
        public TableCellRenderer getCellRenderer(int row, int column) {
            return model.isGroupHeader(row) ? groupHeader : super.getCellRenderer(row, column);
        }
    };
    private final JTextArea detail = new JTextArea();
    private final JLabel source = new JLabel("No change list");
    private final JLabel message = new JLabel(" ");
    // Each status's count, and whether its lines are shown.
    private final Map<ReviewItem.Status, JCheckBox> counts = new EnumMap<>(ReviewItem.Status.class);
    private final JTextField search = new JTextField();
    private final JComboBox<String> groupBy = new JComboBox<>(GROUPINGS);
    private final CardLayout slotCards = new CardLayout();
    private final JPanel slot = new JPanel(slotCards);
    private final JButton applyAll = new JButton("Apply all");
    private final JFileChooser chooser = new JFileChooser();
    private final NumberFormat numbers = NumberFormat.getIntegerInstance();
    private final Runnable onOutOfDate = () -> SwingUtilities.invokeLater(this::showOutOfDate);

    // The text and source of the list being checked or on show, kept for Re-check.
    private String text;
    private String sourceName;
    // Those of the list on show, to go back to when a check is cancelled.
    private String shownText;
    private String shownSource;
    private SwingWorker<ReviewSession, Void> worker;

    @Override
    protected void initialiseOWLView() {
        setLayout(new BorderLayout());
        add(toolbar(), BorderLayout.NORTH);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        // A group header is drawn across its row, so no line or gap between the cells.
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, table.getIntercellSpacing().height));
        table.setRowSorter(new ReviewRowSorter(model, this::rearrange));
        // Narrow line and status columns; type, entity and summary share the rest of the width.
        int digits = table.getFontMetrics(table.getFont()).stringWidth("888,888") + 12;
        fixColumn(ReviewTableModel.LINE, digits);
        fixColumn(ReviewTableModel.STATUS, table.getFontMetrics(table.getFont()).stringWidth("nothing to do") + 34);
        table.getColumnModel().getColumn(ReviewTableModel.STATUS).setCellRenderer(new ReviewRenderers.StatusRenderer());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int row = table.rowAtPoint(e.getPoint());
                if (row >= 0 && model.isGroupHeader(row)) {
                    // The header stays where it is; only the rows below it come or go.
                    model.toggleCollapsed(row);
                    table.setRowSelectionInterval(row, row);
                }
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                showDetail();
            }
        });
        // The detail view of #67 replaces this text.
        detail.setEditable(false);
        detail.setLineWrap(true);
        detail.setWrapStyleWord(true);
        detail.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        // The scroll bar is always there, so the columns do not shift when a long list arrives.
        JScrollPane list = new JScrollPane(table, JScrollPane.VERTICAL_SCROLLBAR_ALWAYS,
                                           JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, list, new JScrollPane(detail));
        split.setResizeWeight(0.6);
        add(split, BorderLayout.CENTER);
        showCounts(null);
    }

    private void fixColumn(int column, int width) {
        table.getColumnModel().getColumn(column).setMinWidth(width);
        table.getColumnModel().getColumn(column).setMaxWidth(width);
        if (column != ReviewTableModel.STATUS) {
            // Centred, so a line number does not run into the status next to it.
            DefaultTableCellRenderer centred = new DefaultTableCellRenderer();
            centred.setHorizontalAlignment(JLabel.CENTER);
            table.getColumnModel().getColumn(column).setCellRenderer(centred);
        }
    }

    private JComponent toolbar() {
        JButton open = new JButton("Open…");
        JButton paste = new JButton("Paste");
        open.addActionListener(e -> open());
        paste.addActionListener(e -> paste());
        applyAll.addActionListener(e -> applyAll());
        applyAll.setEnabled(false);

        JProgressBar progress = new JProgressBar();
        progress.setIndeterminate(true);
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> cancel());
        JButton recheck = new JButton("Re-check");
        recheck.addActionListener(e -> recheck());
        slot.add(new JPanel(), IDLE);
        slot.add(row(progress, cancel), WORKING);
        slot.add(row(new JLabel("The ontology changed. "), recheck), OUT_OF_DATE);
        fixWidth(slot, slot.getPreferredSize().width);

        fixWidth(source, 180);
        // Three rows, so the view fits beside the class hierarchy: actions, counts and messages, then
        // search and grouping.
        JPanel actions = row(open, paste, Box.createHorizontalStrut(8), source, Box.createHorizontalStrut(8), slot,
                             applyAll, Box.createHorizontalGlue());
        JPanel status = row();
        for (ReviewItem.Status st : ReviewItem.Status.values()) {
            // Sized for the largest count, so nothing shifts as numbers change. Unticked hides the status's lines.
            JCheckBox count = new JCheckBox(st + " 888,888", true);
            fixWidth(count, count.getPreferredSize().width + 12);
            count.addActionListener(e -> rearrange(() -> model.showStatuses(shownStatuses())));
            counts.put(st, count);
            status.add(count);
        }
        status.add(message);
        status.add(Box.createHorizontalGlue());
        JPanel bar = new JPanel();
        bar.setLayout(new BoxLayout(bar, BoxLayout.Y_AXIS));
        bar.setBorder(BorderFactory.createEmptyBorder(2, 4, 4, 4));
        bar.add(fixHeight(actions));
        bar.add(fixHeight(status));
        bar.add(fixHeight(arrange()));
        return bar;
    }

    private JPanel arrange() {
        fixWidth(search, 220);
        search.setToolTipText("Lines whose KGCL, or whose entities' names, IRIs or IDs, contain every word");
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                searched();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                searched();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                searched();
            }
        });
        fixWidth(groupBy, groupBy.getPreferredSize().width);
        groupBy.addActionListener(e -> rearrange(
                () -> model.groupBy(ReviewTableModel.Grouping.values()[groupBy.getSelectedIndex()])));
        return row(new JLabel("Search "), search, Box.createHorizontalStrut(12), new JLabel("Group by "), groupBy,
                   Box.createHorizontalGlue());
    }

    private void searched() {
        rearrange(() -> model.search(search.getText()));
    }

    private List<ReviewItem.Status> shownStatuses() {
        List<ReviewItem.Status> shown = new ArrayList<>();
        counts.forEach((status, box) -> {
            if (box.isSelected()) {
                shown.add(status);
            }
        });
        return shown;
    }

    /** Re-sorts, filters or groups the list, keeping the selected line selected while it is shown. */
    private void rearrange(Runnable change) {
        int row = table.getSelectedRow();
        ReviewItem selected = row < 0 ? null : model.getItem(row);
        change.run();
        int now = selected == null ? -1 : model.rowOf(selected);
        if (now >= 0) {
            table.setRowSelectionInterval(now, now);
            table.scrollRectToVisible(table.getCellRect(now, 0, true));
        }
    }

    /** Keeps a row at its preferred height, whatever it shows later. */
    private static JPanel fixHeight(JPanel row) {
        int height = row.getPreferredSize().height;
        row.setMinimumSize(new Dimension(0, height));
        row.setPreferredSize(new Dimension(row.getPreferredSize().width, height));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        row.setAlignmentX(LEFT_ALIGNMENT);
        return row;
    }

    private static JPanel row(Component... components) {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        for (Component c : components) {
            row.add(c);
        }
        return row;
    }

    private static void fixWidth(JComponent c, int width) {
        Dimension size = new Dimension(width, c.getPreferredSize().height);
        c.setPreferredSize(size);
        c.setMinimumSize(size);
        c.setMaximumSize(size);
    }

    private void open() {
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        try {
            start(KgclFiles.read(file.toPath()), file.getName());
        } catch (IOException e) {
            setMessage("Cannot read " + file.getName() + ": " + e.getMessage());
        }
    }

    private void paste() {
        try {
            Object pasted = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            start((String) pasted, "Pasted text");
        } catch (Exception e) {
            setMessage("The clipboard holds no text.");
        }
    }

    private void recheck() {
        if (text != null) {
            start(text, sourceName);
        }
    }

    /** Previews a list in the background; the current one stays on show until it is done. */
    private void start(String kgcl, String name) {
        cancel();
        text = kgcl;
        sourceName = name;
        setSource(name);
        setMessage("Checking…");
        applyAll.setEnabled(false);
        slotCards.show(slot, WORKING);
        OWLModelManager modelManager = getOWLModelManager();
        SwingWorker<ReviewSession, Void> started = new SwingWorker<ReviewSession, Void>() {
            @Override
            protected ReviewSession doInBackground() {
                // As in the Apply dialog, Protégé's current reasoner; only deepen and shallow use it.
                return ReviewSession.open(kgcl, modelManager.getActiveOntology(), modelManager.getReasoner());
            }

            @Override
            protected void done() {
                if (worker == this) {
                    worker = null;
                    finished(this);
                }
            }
        };
        worker = started;
        started.execute();
    }

    private void finished(SwingWorker<ReviewSession, Void> done) {
        ReviewSession session;
        try {
            session = done.get();
        } catch (CancellationException | InterruptedException e) {
            slotCards.show(slot, IDLE);
            setMessage("Cancelled.");
            return;
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            slotCards.show(slot, IDLE);
            if (cause instanceof CancellationException) {
                setMessage("Cancelled.");
            } else {
                logger.error("KGCL preview failed", cause);
                // Most likely the ontology was edited while it was read.
                setMessage("The check failed (" + cause + "). Try Re-check.");
                slotCards.show(slot, OUT_OF_DATE);
            }
            return;
        }
        show(session);
    }

    private void show(ReviewSession session) {
        ReviewSession old = model.getSession();
        if (old != null) {
            old.close();
        }
        model.setSession(session, this::name);
        shownText = text;
        shownSource = sourceName;
        session.addOutOfDateListener(onOutOfDate);
        showCounts(session);
        detail.setText("");
        int errors = session.getCount(ReviewItem.Status.SYNTAX_ERROR);
        setMessage(numbers.format(session.getItems().size()) + " lines checked. "
                   + (errors > 0 ? "Fix the syntax errors to apply." : "Nothing is applied yet."));
        if (session.isOutOfDate()) {
            showOutOfDate();
        } else {
            slotCards.show(slot, IDLE);
            applyAll.setEnabled(session.getChangeset().canApply());
        }
    }

    /** An entity's name as the user has chosen to see names (label, ID, ...). */
    private String name(IRI iri) {
        OWLModelManager modelManager = getOWLModelManager();
        for (OWLEntity entity : modelManager.getOWLEntityFinder().getEntities(iri)) {
            return modelManager.getRendering(entity);
        }
        return modelManager.getRendering(iri);
    }

    private void showOutOfDate() {
        if (worker == null && model.getSession() != null && model.getSession().isOutOfDate()) {
            slotCards.show(slot, OUT_OF_DATE);
            applyAll.setEnabled(false);
        }
    }

    private void cancel() {
        if (worker != null) {
            SwingWorker<ReviewSession, Void> running = worker;
            worker = null;
            running.cancel(true);
            // Back to the list on show, if any.
            text = shownText;
            sourceName = shownSource;
            setSource(shownSource == null ? "No change list" : shownSource);
            slotCards.show(slot, IDLE);
            setMessage("Cancelled.");
            showOutOfDate();
        }
    }

    private void applyAll() {
        ReviewSession session = model.getSession();
        if (session == null || session.isOutOfDate()) {
            return;
        }
        applyAll.setEnabled(false);
        try {
            setMessage(KgclApplier.apply(getOWLModelManager(), session.getChangeset()));
        } catch (RuntimeException e) {
            logger.error("Applying KGCL changes failed", e);
            setMessage(ChangesetReport.applyFailed(e));
        }
    }

    private void showDetail() {
        int row = table.getSelectedRow();
        if (row < 0) {
            detail.setText("");
            return;
        }
        ReviewItem item = model.getItem(table.convertRowIndexToModel(row));
        if (item == null) {
            // A group header.
            detail.setText("");
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Line ").append(item.getLine()).append(": ").append(item.getStatus()).append("\n\n");
        sb.append(item.getText()).append('\n');
        if (item.getReason() != null) {
            sb.append('\n').append(item.getReason()).append('\n');
        }
        detail.setText(sb.toString());
        detail.setCaretPosition(0);
    }

    private void showCounts(ReviewSession session) {
        counts.forEach((status, box) -> box.setText(
                status + " " + numbers.format(session == null ? 0 : session.getCount(status))));
    }

    private void setSource(String name) {
        source.setText(name);
        source.setToolTipText(name);
    }

    /** One line; a long message is cut off, with the whole text as a tooltip. */
    private void setMessage(String text) {
        message.setText(text);
        message.setToolTipText(text);
    }

    @Override
    protected void disposeOWLView() {
        cancel();
        ReviewSession session = model.getSession();
        if (session != null) {
            session.close();
        }
    }
}
