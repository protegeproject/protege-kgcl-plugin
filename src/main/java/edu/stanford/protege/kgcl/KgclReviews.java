package edu.stanford.protege.kgcl;

import org.protege.editor.owl.OWLEditorKit;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Where other code finds the KGCL Review views and adds to them. An extension registered here is
 * installed in every view, those open now and those opened later. Use it on the Swing thread.
 */
public final class KgclReviews {

    private static final List<ReviewExtension> extensions = new CopyOnWriteArrayList<>();
    // One view per Protégé window (editor kit) at most is found; weak, so a closed window is let go.
    private static final Map<Object, KgclReview> views = new WeakHashMap<>();

    private KgclReviews() {
    }

    /** Installs an extension in every view, now and when one opens. */
    public static void register(ReviewExtension extension) {
        extensions.add(extension);
        for (KgclReview review : List.copyOf(views.values())) {
            extension.install(review);
        }
    }

    public static void unregister(ReviewExtension extension) {
        extensions.remove(extension);
    }

    /** The KGCL Review view open in a Protégé window, or null when the window has none. */
    public static KgclReview find(OWLEditorKit editorKit) {
        return viewOf(editorKit);
    }

    static KgclReview viewOf(Object editorKit) {
        return views.get(editorKit);
    }

    /** A view has opened: registers it, and installs every extension in it. */
    static void opened(Object editorKit, KgclReview review) {
        views.put(editorKit, review);
        for (ReviewExtension extension : extensions) {
            extension.install(review);
        }
    }

    static void closed(Object editorKit, KgclReview review) {
        views.remove(editorKit, review);
    }
}
