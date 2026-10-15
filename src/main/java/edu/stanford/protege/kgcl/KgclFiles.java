package edu.stanford.protege.kgcl;

import org.incenp.obofoundry.kgcl.KGCLWriter;
import org.incenp.obofoundry.kgcl.RejectedChange;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads and writes KGCL files as UTF-8. */
final class KgclFiles {

    private KgclFiles() {
    }

    static String read(Path file) throws IOException {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            throw new IOException("the file is not UTF-8 text", e);
        }
    }

    /** Saves KGCL text exactly as the user typed it. */
    static void write(Path file, String kgcl) throws IOException {
        Files.writeString(file, kgcl, StandardCharsets.UTF_8);
    }

    /** Writes the rejected changes, each preceded by its rejection reason as a comment. */
    static void writeRejected(KgclChangeset cs, Writer out) throws IOException {
        KGCLWriter writer = new KGCLWriter(out);
        try {
            writer.setPrefixManager(cs.getPrefixManager());
            for (RejectedChange rejected : cs.getRejectedChanges()) {
                writer.write(rejected.getReason());
                writer.write(rejected.getChange());
            }
        } finally {
            writer.close();
        }
    }

    static void writeRejected(KgclChangeset cs, Path file) throws IOException {
        // Not KGCLWriter's file constructors: they use the platform's default encoding.
        writeRejected(cs, Files.newBufferedWriter(file, StandardCharsets.UTF_8));
    }
}
