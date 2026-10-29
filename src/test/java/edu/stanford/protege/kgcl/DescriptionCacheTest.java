package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;
import org.semanticweb.owlapi.model.IRI;
import org.semanticweb.owlapi.reasoner.structural.StructuralReasonerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class DescriptionCacheTest {

    private final Pizza pizza = new Pizza();
    private final DescriptionCache cache = new DescriptionCache();
    private final List<Integer> described = new ArrayList<>();
    private final Function<ReviewItem, ChangeDescription> describe = item -> {
        described.add(item.getLine());
        return ChangeDescriber.describe(item, pizza.ontology, IRI::getShortForm);
    };

    private List<ReviewItem> items(int n) {
        StringBuilder kgcl = new StringBuilder();
        for (int i = 0; i < n; i++) {
            kgcl.append("create exact synonym 's").append(i).append("' for pizza:Margherita\n");
        }
        return ReviewSession.open(kgcl.toString(), pizza.ontology,
                                  new StructuralReasonerFactory().createReasoner(pizza.ontology)).getItems();
    }

    @Test
    void anItemShownAgainIsNotDescribedAgain() {
        List<ReviewItem> items = items(2);
        ChangeDescription first = cache.get(items.get(0), describe);
        cache.get(items.get(1), describe);

        assertSame(first, cache.get(items.get(0), describe));
        assertEquals(List.of(1, 2), described);
    }

    @Test
    void onlyTheLastFewAreKept() {
        List<ReviewItem> items = items(DescriptionCache.SIZE + 1);
        items.forEach(item -> cache.get(item, describe));
        // Line 1 was the least recently shown, so it was dropped; line 2 is still there.
        cache.get(items.get(1), describe);
        cache.get(items.get(0), describe);

        assertEquals(DescriptionCache.SIZE, cache.size());
        assertEquals(DescriptionCache.SIZE + 2, described.size());
        assertEquals(1, (int) described.get(described.size() - 1));
    }

    @Test
    void clearForgetsEverything() {
        List<ReviewItem> items = items(1);
        cache.get(items.get(0), describe);
        cache.clear();
        cache.get(items.get(0), describe);

        assertEquals(List.of(1, 1), described);
    }
}
