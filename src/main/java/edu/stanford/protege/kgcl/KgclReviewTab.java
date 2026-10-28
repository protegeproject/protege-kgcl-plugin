package edu.stanford.protege.kgcl;

import org.protege.editor.owl.ui.OWLWorkspaceViewsTab;

/**
 * The KGCL Review tab (layout in viewconfig-kgclreviewtab.xml). Protégé loads a tab's class
 * through the bundle that declares it, so the tab must be a class of this bundle: naming
 * Protégé's own class in plugin.xml fails, since nothing here imports its package.
 */
public class KgclReviewTab extends OWLWorkspaceViewsTab {
}
