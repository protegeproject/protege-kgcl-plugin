package edu.stanford.protege.kgcl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KgclFileChoicesTest {

    @TempDir
    Path dir;

    private Path file(String name) throws Exception {
        Path f = dir.resolve(name);
        Files.createDirectories(f.getParent());
        Files.writeString(f, "create class <http://example.org/A> 'A'\n");
        return f.toAbsolutePath().normalize();
    }

    @Test
    void aFileOpenedAgainMovesToTheFrontOnce() throws Exception {
        Path a = file("a.kgcl"), b = file("b.kgcl");
        List<String> recent = KgclFileChoices.withRecent(KgclFileChoices.withRecent(List.of(), a), b);
        assertEquals(List.of(b.toString(), a.toString()), recent);
        assertEquals(List.of(a.toString(), b.toString()), KgclFileChoices.withRecent(recent, a));
    }

    @Test
    void theRecentListKeepsTenFiles() {
        List<String> recent = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            recent = KgclFileChoices.withRecent(recent, dir.resolve(i + ".kgcl"));
        }
        assertEquals(KgclFileChoices.MAX_RECENT, recent.size());
        assertTrue(recent.get(0).endsWith("14.kgcl"));
    }

    @Test
    void recentFilesComeFirstThenTheKgclFilesNextToTheOntology() throws Exception {
        Path elsewhere = file("other/run3.kgcl");
        Path one = file("demo/01-first-line.kgcl"), two = file("demo/02-pizza-clean.kgcl");
        file("demo/pizza.owl");
        List<KgclFileChoices.Choice> choices =
                KgclFileChoices.choices(List.of(elsewhere.toString()), dir.resolve("demo"));
        assertEquals(List.of(elsewhere, one, two), choices.stream().map(KgclFileChoices.Choice::file).toList());
        assertTrue(choices.get(0).recent() && !choices.get(0).nextToOntology());
        assertTrue(!choices.get(1).recent() && choices.get(1).nextToOntology());
    }

    @Test
    void aRecentFileNextToTheOntologyIsListedOnceWithBothMarks() throws Exception {
        Path one = file("demo/01-first-line.kgcl");
        List<KgclFileChoices.Choice> choices = KgclFileChoices.choices(List.of(one.toString()), dir.resolve("demo"));
        assertEquals(1, choices.size());
        assertTrue(choices.get(0).recent() && choices.get(0).nextToOntology());
    }

    @Test
    void recentFilesThatAreGoneAreLeftOut() throws Exception {
        List<KgclFileChoices.Choice> choices =
                KgclFileChoices.choices(List.of(dir.resolve("gone.kgcl").toString()), null);
        assertTrue(choices.isEmpty());
    }

    @Test
    void theAnswerGivesNameFolderAndLocation() throws Exception {
        Path one = file("demo/01-first-line.kgcl");
        String answer = ListKgclFilesToolFactory.list(KgclFileChoices.choices(List.of(), dir.resolve("demo")));
        JsonNode j = new ObjectMapper().readTree(answer);
        JsonNode f = j.get("files").get(0);
        assertEquals("01-first-line.kgcl", f.get("name").asText());
        assertEquals("demo", f.get("folder").asText());
        assertEquals(one.toString(), f.get("location").asText());
        assertEquals(ListKgclFilesToolFactory.NEXT, j.get("next").asText());
    }

    @Test
    void onlyListedLocationsAreAllowed() throws Exception {
        Path one = file("demo/01-first-line.kgcl");
        List<KgclFileChoices.Choice> choices = KgclFileChoices.choices(List.of(), dir.resolve("demo"));
        assertEquals(one, OpenKgclFileToolFactory.allowed(one.toString(), choices));
        assertEquals(one, OpenKgclFileToolFactory.allowed("file:" + one, choices));
        assertEquals(one, OpenKgclFileToolFactory.allowed(one.toUri().toString(), choices));   // file:///…
        assertNull(OpenKgclFileToolFactory.allowed("file:not a uri", choices));
        assertNull(OpenKgclFileToolFactory.allowed(dir.resolve("demo/../demo/x.kgcl").toString(), choices));
        assertNull(OpenKgclFileToolFactory.allowed("/etc/passwd", choices));
    }

    @Test
    void aBlankOrMissingLocationMeansTheOpenDialog() throws Exception {
        assertNull(OpenKgclFileToolFactory.locationOf("{}"));
        assertNull(OpenKgclFileToolFactory.locationOf("{\"location\":\"\"}"));
        assertNull(OpenKgclFileToolFactory.locationOf(""));
        assertEquals("/a/b.kgcl", OpenKgclFileToolFactory.locationOf("{\"location\":\" /a/b.kgcl \"}"));
        assertThrows(IllegalArgumentException.class, () -> OpenKgclFileToolFactory.locationOf("[1]"));
    }
}
