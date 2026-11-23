package edu.stanford.protege.kgcl;

import org.protege.editor.core.prefs.Preferences;
import org.protege.editor.core.prefs.PreferencesManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The KGCL files an agent may open: the ones opened in the Review tab lately (newest first, at most
 * {@link #MAX_RECENT}) and the .kgcl files next to the active ontology. Only these, so an agent cannot
 * read files the user never pointed at.
 */
final class KgclFileChoices {

    static final int MAX_RECENT = 10;
    private static final String PREFS_SET = "edu.stanford.protege.kgcl";
    private static final String PREFS_KEY = "recentFiles";

    private KgclFileChoices() {
    }

    /** One file to offer: where it is, and why it is offered. */
    record Choice(Path file, boolean recent, boolean nextToOntology) {
    }

    /** The recent list with this file in front, without duplicates, cut to {@link #MAX_RECENT}. */
    static List<String> withRecent(List<String> recent, Path file) {
        String path = file.toAbsolutePath().normalize().toString();
        List<String> updated = new ArrayList<>();
        updated.add(path);
        recent.stream().filter(p -> !p.equals(path)).limit(MAX_RECENT - 1).forEach(updated::add);
        return updated;
    }

    /** Recent files that still exist first, then the .kgcl files in the ontology's folder, each file once. */
    static List<Choice> choices(List<String> recent, Path ontologyFolder) {
        Map<Path, Choice> all = new LinkedHashMap<>();
        for (String p : recent) {
            Path file = Path.of(p).toAbsolutePath().normalize();
            if (Files.isRegularFile(file)) {
                all.put(file, new Choice(file, true, false));
            }
        }
        for (Path file : kgclFilesIn(ontologyFolder)) {
            Path key = file.toAbsolutePath().normalize();
            Choice seen = all.get(key);
            all.put(key, new Choice(key, seen != null, true));
        }
        return new ArrayList<>(all.values());
    }

    private static List<Path> kgclFilesIn(Path folder) {
        if (folder == null || !Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".kgcl"))
                    .filter(Files::isRegularFile)
                    .sorted()
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    // Protégé's preferences: kept between sessions, for every window.

    static List<String> loadRecent() {
        return prefs().getStringList(PREFS_KEY, new ArrayList<>());
    }

    static void remember(Path file) {
        prefs().putStringList(PREFS_KEY, withRecent(loadRecent(), file));
    }

    private static Preferences prefs() {
        return PreferencesManager.getInstance().getApplicationPreferences(PREFS_SET);
    }
}
