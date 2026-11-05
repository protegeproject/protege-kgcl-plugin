package edu.stanford.protege.kgcl;

import org.protege.editor.owl.ui.action.ProtegeOWLAction;

import javax.swing.SwingUtilities;
import java.awt.Frame;
import java.awt.event.ActionEvent;

/** Tools → Apply KGCL…: opens the dialog for the active ontology. */
public class ApplyKgclAction extends ProtegeOWLAction {

    @Override
    public void initialise() {
    }

    @Override
    public void dispose() {
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Frame owner = (Frame) SwingUtilities.getAncestorOfClass(Frame.class, getOWLWorkspace());
        new ApplyKgclDialog(owner, getOWLEditorKit(), "").setVisible(true);
    }
}
