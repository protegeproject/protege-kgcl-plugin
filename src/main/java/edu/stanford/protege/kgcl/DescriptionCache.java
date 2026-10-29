package edu.stanford.protege.kgcl;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * The descriptions of the last few items shown in the detail, so stepping back and forth does not
 * describe the same change again (a delete scans the whole ontology). Descriptions are made only
 * when an item is selected. Forget everything when the session or the naming changes.
 */
final class DescriptionCache {

    static final int SIZE = 16;

    private final Map<ReviewItem, ChangeDescription> recent = new LinkedHashMap<ReviewItem, ChangeDescription>(
            SIZE * 2, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<ReviewItem, ChangeDescription> eldest) {
            return size() > SIZE;
        }
    };

    /** The item's description, made with {@code describe} unless it is one of the last few. */
    ChangeDescription get(ReviewItem item, Function<ReviewItem, ChangeDescription> describe) {
        return recent.computeIfAbsent(item, describe);
    }

    void clear() {
        recent.clear();
    }

    int size() {
        return recent.size();
    }
}
