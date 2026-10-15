package edu.stanford.protege.kgcl;

import org.protege.editor.owl.model.ChangeListMinimizer;
import org.protege.editor.owl.model.OWLModelManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Lets the user type, open or save KGCL, check it against the active ontology, apply it, and save
 * the changes that were rejected.
 */
final class ApplyKgclDialog extends JDialog {

    private static final Logger logger = LoggerFactory.getLogger(ApplyKgclDialog.class);

    private final OWLModelManager modelManager;
    private final JTextArea input = new JTextArea(14, 80);
    private final JTextArea details = new JTextArea(10, 80);
    private final JLabel status = new JLabel("Type or open KGCL changes, then Check.");
    private final JButton apply = new JButton("Apply");
    private final JButton saveRejected = new JButton("Save rejected…");
    private final JFileChooser chooser = new JFileChooser();
    // The file the text was opened from or saved to, if any.
    private File file;
    // The result of the last Check or Apply, while it still describes the text.
    private KgclChangeset checked;

    ApplyKgclDialog(Frame owner, OWLModelManager modelManager) {
        super(owner, "Apply KGCL", true);
        this.modelManager = modelManager;

        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, input.getFont().getSize());
        input.setFont(mono);
        details.setFont(mono);
        details.setEditable(false);
        // Results describe the text as it was checked; after an edit they no longer apply.
        input.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { textChanged(); }
            public void removeUpdate(DocumentEvent e) { textChanged(); }
            public void changedUpdate(DocumentEvent e) { textChanged(); }
        });

        JButton open = new JButton("Open…");
        JButton save = new JButton("Save…");
        JButton check = new JButton("Check");
        JButton close = new JButton("Close");
        open.addActionListener(e -> open());
        save.addActionListener(e -> save());
        check.addActionListener(e -> check());
        apply.addActionListener(e -> apply());
        saveRejected.addActionListener(e -> saveRejected());
        close.addActionListener(e -> dispose());
        apply.setEnabled(false);
        saveRejected.setEnabled(false);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(open);
        buttons.add(save);
        buttons.add(check);
        buttons.add(apply);
        buttons.add(saveRejected);
        buttons.add(close);

        JPanel south = new JPanel(new BorderLayout());
        status.setBorder(BorderFactory.createEmptyBorder(4, 6, 0, 6));
        south.add(status, BorderLayout.NORTH);
        south.add(buttons, BorderLayout.SOUTH);

        JPanel center = new JPanel(new BorderLayout(0, 6));
        center.add(new JScrollPane(input), BorderLayout.CENTER);
        center.add(new JScrollPane(details), BorderLayout.SOUTH);

        JLabel target = new JLabel("Changes for: " + modelManager.getRendering(modelManager.getActiveOntology()));
        target.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        add(target, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);
        pack();
        setLocationRelativeTo(owner);
    }

    private KgclChangeset prepareAndShow() {
        KgclChangeset cs = KgclChangeset.prepare(input.getText(), modelManager.getActiveOntology(),
                                                 modelManager.getReasoner());
        details.setText(ChangesetReport.details(cs, modelManager::getRendering));
        details.setCaretPosition(0);
        setStatus(ChangesetReport.summary(cs));
        checked = cs;
        saveRejected.setEnabled(!cs.getRejectedChanges().isEmpty());
        return cs;
    }

    private void textChanged() {
        apply.setEnabled(false);
        saveRejected.setEnabled(false);
        checked = null;
    }

    private void check() {
        KgclChangeset cs = prepareAndShow();
        setStatus(ChangesetReport.preview(cs));
        apply.setEnabled(cs.canApply());
    }

    private void apply() {
        // Prepare again: the ontology may have been edited since the check.
        KgclChangeset cs = prepareAndShow();
        apply.setEnabled(false);
        if (!cs.canApply()) {
            setStatus("Nothing applied. " + ChangesetReport.summary(cs));
            return;
        }
        // Protégé applies the changes after the same minimisation, so this is what it will apply.
        int applied = new ChangeListMinimizer().getMinimisedChanges(cs.getOwlChanges()).size();
        try {
            if (applied > 0) {
                modelManager.applyChanges(cs.getOwlChanges());
            }
            setStatus(ChangesetReport.applied(cs, applied));
        } catch (RuntimeException e) {
            logger.error("Applying KGCL changes failed", e);
            setStatus(ChangesetReport.applyFailed(e));
            apply.setEnabled(true);
        }
    }

    private void open() {
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        try {
            input.setText(KgclFiles.read(selected.toPath()));
            input.setCaretPosition(0);
            file = selected;
            check();
        } catch (IOException e) {
            setStatus("Cannot read " + selected.getName() + ": " + e.getMessage());
        }
    }

    private void save() {
        Path target = chooseSaveTarget(file != null ? file : new File("changes.kgcl"));
        if (target == null) {
            return;
        }
        try {
            KgclFiles.write(target, input.getText());
            file = target.toFile();
            setStatus("Saved " + target.getFileName() + ".");
        } catch (IOException e) {
            setStatus("Cannot save " + target.getFileName() + ": " + e.getMessage());
        }
    }

    /** Saves the changes the last check rejected, with the reasons, to fix and apply later. */
    private void saveRejected() {
        if (checked == null) {
            return;
        }
        KgclChangeset rejected = checked;
        Path target = chooseSaveTarget(new File(file != null ? file.getPath() + ".rej" : "rejected.kgcl"));
        if (target == null) {
            return;
        }
        try {
            KgclFiles.writeRejected(rejected, target);
            setStatus("Saved " + rejected.getRejectedChanges().size() + " rejected to " + target.getFileName() + ".");
        } catch (IOException e) {
            setStatus("Cannot save " + target.getFileName() + ": " + e.getMessage());
        }
    }

    /** Asks for a file to save to, suggesting {@code suggested}; asks before overwriting. */
    private Path chooseSaveTarget(File suggested) {
        chooser.setSelectedFile(suggested);
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File target = chooser.getSelectedFile();
        if (target.exists() && JOptionPane.showConfirmDialog(this, target.getName() + " exists. Replace it?",
                "Save KGCL", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return null;
        }
        return target.toPath();
    }

    /** Shows a message in the status line, with the full text as a tooltip. */
    private void setStatus(String text) {
        // A label shows one line and cuts a long message off, so the dialog never grows.
        status.setText(text);
        status.setToolTipText(text);
    }
}
