package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** KGCL text as people actually type it, paste it or save it from other tools. */
class InputEdgeCasesTest {

    private final Pizza pizza = new Pizza();

    @Test
    void windowsLineEndings() {
        pizza.apply("create exact synonym 'a' for pizza:Margherita\r\ncreate exact synonym 'b' for pizza:Margherita\r\n");

        assertEquals(Set.of("pizza margherita", "a", "b"), pizza.values("Margherita", Pizza.SYNONYM));
    }

    @Test
    void commentsBlankLinesAndIndentation() {
        KgclChangeset cs = pizza.apply("# reviewed by the pizza team\n\n   create exact synonym 'a' for pizza:Margherita   \n\n# end\n");

        assertEquals(1, cs.getChanges().size());
    }

    @Test
    void whitespaceOnlyHasNothingToApply() {
        KgclChangeset cs = pizza.prepare("   \n\t\n");

        assertTrue(cs.getSyntaxErrors().isEmpty());
        assertFalse(cs.canApply());
    }

    @Test
    void doubleQuotedStringsMayContainApostrophes() {
        pizza.apply("create exact synonym \"queen's pizza\" for pizza:Margherita");

        assertTrue(pizza.values("Margherita", Pizza.SYNONYM).contains("queen's pizza"));
    }

    @Test
    void unicodeSurvives() {
        pizza.apply("create exact synonym 'pizza ai quattro formaggi – ñ é 日本' for pizza:Margherita");

        assertTrue(pizza.values("Margherita", Pizza.SYNONYM).contains("pizza ai quattro formaggi – ñ é 日本"));
    }

    @Test
    void aLabelInAnotherLanguageStillResolves() {
        pizza.apply("create edge 'Margherita' rdfs:subClassOf pizza:VegetarianPizza");

        assertTrue(pizza.isSubClassOf("Margherita", "VegetarianPizza"));
    }

    @Test
    void anUnknownLabelIsASyntaxErrorThatNamesIt() {
        KgclChangeset cs = pizza.prepare("create edge 'calzone' rdfs:subClassOf pizza:Pizza");

        assertEquals(1, cs.getSyntaxErrors().size());
        assertTrue(cs.getSyntaxErrors().get(0).getMessage().contains("calzone"));
    }

    @Test
    void aHyphenIsNotAllowedInACurie() {
        KgclChangeset cs = pizza.prepare("create class pizza:Quattro-Formaggi 'quattro formaggi'");

        assertFalse(cs.getSyntaxErrors().isEmpty());
        assertEquals(1, cs.getSyntaxErrors().get(0).getLine());
    }

    @Test
    void aFullIriMayContainAHyphen() {
        pizza.apply("create class <" + Pizza.NS + "Quattro-Formaggi> 'quattro formaggi'");

        assertEquals(Set.of("quattro formaggi"), pizza.labels("Quattro-Formaggi"));
    }

    @Test
    void errorsOnSeveralLinesAreAllReported() {
        KgclChangeset cs = pizza.prepare("creat class pizza:A 'a'\n"
                                         + "create exact synonym 'ok' for pizza:Margherita\n"
                                         + "renam pizza:Margherita from 'margherita' to 'x'\n");

        assertEquals(Set.of(1, 3), cs.getSyntaxErrors().stream().map(e -> e.getLine()).collect(
                java.util.stream.Collectors.toSet()));
    }

    @Test
    void aThousandLinesArePreparedQuickly() {
        StringBuilder kgcl = new StringBuilder();
        for (int i = 0; i < 1000; i++) {
            kgcl.append("create class pizza:P").append(i).append(" 'pizza number ").append(i).append("'\n");
        }
        long start = System.nanoTime();
        KgclChangeset cs = pizza.prepare(kgcl.toString());
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertEquals(1000, cs.getChanges().size());
        assertTrue(cs.canApply());
        assertTrue(millis < 5000, "took " + millis + " ms");
    }

    @Test
    void aPastedByteOrderMarkIsIgnored() {
        assertTrue(pizza.prepare("\uFEFFcreate exact synonym 'a' for pizza:Margherita").getSyntaxErrors().isEmpty());
    }
}
