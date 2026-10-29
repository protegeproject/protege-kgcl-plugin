package edu.stanford.protege.kgcl;

/** Something that adds to every KGCL Review view: columns, detail sections, toolbar actions, listeners. */
public interface ReviewExtension {

    /** Adds to one view; called once per view, on the Swing thread. */
    void install(KgclReview review);
}
