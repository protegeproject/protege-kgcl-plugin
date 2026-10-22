package edu.stanford.protege.kgcl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.incenp.obofoundry.kgcl.KGCLReader;
import org.incenp.obofoundry.kgcl.KGCLSyntaxError;
import org.incenp.obofoundry.kgcl.model.Change;
import org.incenp.obofoundry.kgcl.model.NewSynonym;
import org.incenp.obofoundry.kgcl.model.NodeRename;
import org.junit.jupiter.api.Test;

/**
 * Checks the parts of kgcl-core that the plugin relies on, so that a library upgrade
 * that changes them fails here first.
 */
class KgclCoreParsingTest {

    private static final String PIZZA = "http://example.invalid/ontologies/pizza/pizza.owl#";

    private static List<Change> parse(String text) {
        KGCLReader reader = new KGCLReader();
        reader.setPrefixMap(Map.of("pizza", PIZZA));
        assertTrue(reader.read(text, true), () -> "unexpected syntax errors: " + reader.getErrors());
        return reader.getChangeSet();
    }

    @Test
    void renameIsParsedWithOldAndNewLabel() {
        List<Change> changes = parse("rename pizza:Margherita from 'margherita' to 'pizza margherita'");

        assertEquals(1, changes.size());
        NodeRename rename = assertInstanceOf(NodeRename.class, changes.get(0));
        assertEquals("margherita", rename.getOldValue());
        assertEquals("pizza margherita", rename.getNewValue());
    }

    @Test
    void curieIsExpandedWithThePrefixMap() {
        NodeRename rename = (NodeRename) parse("rename pizza:Margherita from 'a' to 'b'").get(0);

        assertEquals(PIZZA + "Margherita", rename.getAboutNode().getId());
    }

    @Test
    void languageTagIsKept() {
        NewSynonym synonym = (NewSynonym) parse("create exact synonym 'pizza margherita'@it for pizza:Margherita").get(0);

        assertEquals("pizza margherita", synonym.getNewValue());
        assertEquals("it", synonym.getNewLanguage());
    }

    @Test
    void severalLinesKeepTheirOrder() {
        List<Change> changes = parse(
                "rename pizza:A from 'a' to 'b'\n"
                + "create exact synonym 'x' for pizza:A\n");

        assertEquals(2, changes.size());
        assertInstanceOf(NodeRename.class, changes.get(0));
        assertInstanceOf(NewSynonym.class, changes.get(1));
    }

    @Test
    void syntaxErrorIsReportedWithItsLine() {
        KGCLReader reader = new KGCLReader();

        assertFalse(reader.read("rename pizza:A from 'a' to 'b'\nrenam pizza:A from 'b' to 'c'\n", true));
        KGCLSyntaxError error = reader.getErrors().get(0);
        assertEquals(2, error.getLine());
    }
}
