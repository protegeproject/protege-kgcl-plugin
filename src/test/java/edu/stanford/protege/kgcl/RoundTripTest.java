package edu.stanford.protege.kgcl;

import org.incenp.obofoundry.kgcl.model.Change;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.semanticweb.owlapi.model.OWLOntologyChange;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks that KGCL written back to text means the same thing when it is read again. */
class RoundTripTest {

    private final Pizza pizza = new Pizza();

    @ParameterizedTest
    @ValueSource(strings = {
            "rename pizza:Margherita from 'margherita' to 'margherita pizza'",
            "rename pizza:Margherita from 'Margherita'@it to 'Pizza Margherita'@it",
            "create class pizza:Hawaiian 'hawaiian'",
            "create relation pizza:hasBase 'has base'",
            "create instance pizza:MyLunch 'my lunch'",
            "create annotation property pizza:spiciness 'spiciness'",
            "create edge pizza:Margherita rdfs:subClassOf pizza:VegetarianPizza",
            "create edge pizza:Margherita pizza:hasTopping pizza:TomatoTopping",
            "delete edge pizza:Margherita rdfs:subClassOf pizza:NamedPizza",
            "move pizza:Margherita from pizza:NamedPizza to pizza:VegetarianPizza",
            "deepen pizza:VegetarianPizza from pizza:Pizza to pizza:NamedPizza",
            "shallow pizza:Margherita from pizza:NamedPizza to pizza:Pizza",
            "change relationship between pizza:MozzarellaTopping and pizza:Food from pizza:hasIngredient to pizza:hasTopping",
            "create exact synonym 'queen margherita' for pizza:Margherita",
            "create exact synonym 'pizza ai quattro formaggi – ñ'@it for pizza:Margherita",
            "remove synonym 'pizza margherita' for pizza:Margherita",
            "change synonym from 'pizza margherita' to 'margherita napoletana' for pizza:Margherita",
            "add definition \"A pizza with tomato, cheese and pepperoni.\" to pizza:American",
            "remove definition for pizza:Margherita",
            "change definition of pizza:Margherita to 'The classic pizza.'",
            "obsolete pizza:American",
            "obsolete pizza:American with replacement pizza:Margherita",
            "delete pizza:American",
            "add pizza:Margherita to subset pizza:classic",
            "create edge 'margherita' rdfs:subClassOf 'vegetarian pizza'",
    })
    void writtenKgclMeansTheSameWhenReadAgain(String kgcl) {
        KgclChangeset original = pizza.prepare(kgcl);
        assertTrue(original.getSyntaxErrors().isEmpty(), original.getSyntaxErrors().toString());
        String written = render(original);

        KgclChangeset reread = pizza.prepare(written);

        assertTrue(reread.getSyntaxErrors().isEmpty(), written + " → " + reread.getSyntaxErrors());
        assertEquals(written, render(reread), "writing is stable");
        assertEquals(changes(original), changes(reread), "same OWL changes for: " + written);
        assertEquals(original.getRejectedChanges().size(), reread.getRejectedChanges().size());
    }

    private static String render(KgclChangeset cs) {
        StringBuilder sb = new StringBuilder();
        for (Change change : cs.getChanges()) {
            sb.append(cs.render(change)).append('\n');
        }
        return sb.toString();
    }

    private static Set<OWLOntologyChange> changes(KgclChangeset cs) {
        return new HashSet<>(cs.getOwlChanges());
    }
}
