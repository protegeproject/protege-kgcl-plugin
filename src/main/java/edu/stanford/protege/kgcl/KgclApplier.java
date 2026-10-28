package edu.stanford.protege.kgcl;

import org.protege.editor.owl.model.ChangeListMinimizer;
import org.protege.editor.owl.model.OWLModelManager;

/** Applies a prepared change list in Protégé: the Apply KGCL dialog and the review view share it. */
final class KgclApplier {

    private KgclApplier() {
    }

    /**
     * Applies the changes that can be applied (rejected lines are skipped) as one edit, which
     * Edit → Undo takes back. Applies nothing if anything stops the list (see
     * {@link KgclChangeset#canApply()}).
     *
     * @return The message to show.
     * @throws RuntimeException If Protégé could not apply the changes.
     */
    static String apply(OWLModelManager modelManager, KgclChangeset cs) {
        if (!cs.canApply()) {
            return "Nothing applied. " + ChangesetReport.summary(cs);
        }
        // Protégé applies the changes after the same minimisation, so this is what it will apply.
        int applied = new ChangeListMinimizer().getMinimisedChanges(cs.getOwlChanges()).size();
        if (applied > 0) {
            modelManager.applyChanges(cs.getOwlChanges());
        }
        return ChangesetReport.applied(cs, applied);
    }
}
