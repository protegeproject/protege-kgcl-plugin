package edu.stanford.protege.kgcl;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks the manifest and contents of the built bundle. Runs after packaging, in mvn verify. */
class BundleManifestIT {

    private static JarFile jar;
    private static Attributes manifest;

    @BeforeAll
    static void open() throws IOException {
        jar = new JarFile(System.getProperty("bundle.jar"));
        manifest = jar.getManifest().getMainAttributes();
    }

    /** Splits an OSGi header on the commas between entries, not the ones inside version ranges. */
    private static List<String> entries(String header) {
        return Arrays.stream(manifest.getValue(header).split(",(?=[^\\]\\)]*(?:[\\[(]|$))"))
                     .map(String::trim)
                     .collect(Collectors.toList());
    }

    private static List<String> embedded() {
        return entries("Bundle-ClassPath");
    }

    @Test
    void isASingletonBundle() {
        assertEquals("protege-kgcl-plugin;singleton:=true", manifest.getValue("Bundle-SymbolicName"));
    }

    @Test
    void embedsKgclCoreAndItsDependencies() {
        List<String> embedded = embedded();
        String kgcl = System.getProperty("kgcl.version");

        assertTrue(embedded.contains("kgcl-core-" + kgcl + ".jar"), embedded.toString());
        assertTrue(embedded.stream().anyMatch(j -> j.startsWith("dicer-lib-")), embedded.toString());
        assertTrue(embedded.stream().anyMatch(j -> j.startsWith("antlr4-runtime-")), embedded.toString());
        assertTrue(embedded.stream().anyMatch(j -> j.startsWith("linkml-core-")), embedded.toString());
    }

    @Test
    void embedsOneJacksonVersion() {
        String jackson = System.getProperty("jackson.version");

        List<String> wrong = embedded().stream()
                                       .filter(j -> j.startsWith("jackson-") && !j.startsWith("jackson-annotations-"))
                                       .filter(j -> !j.endsWith("-" + jackson + ".jar"))
                                       .collect(Collectors.toList());
        assertEquals(List.of(), wrong);
    }

    @Test
    void doesNotEmbedWhatProtegeProvides() {
        for (String j : embedded()) {
            assertFalse(j.startsWith("owlapi") || j.startsWith("slf4j") || j.startsWith("guava")
                        || j.startsWith("protege"), j);
        }
    }

    @Test
    void requiresProtegeFiveAndOwlApiFour() {
        List<String> imports = entries("Import-Package");

        assertTrue(imports.contains("org.semanticweb.owlapi.model;version=\"[4.5,5)\""), imports.toString());
        assertTrue(imports.contains("org.protege.editor.owl.model;version=\"[5.6,6)\""), imports.toString());
        assertTrue(imports.stream().anyMatch(i -> i.startsWith("org.slf4j;")), imports.toString());
    }

    @Test
    void importsNoJavaPackages() {
        assertTrue(entries("Import-Package").stream().noneMatch(i -> i.startsWith("java.")));
    }

    @Test
    void exportsNothing() {
        assertNull(manifest.getValue("Export-Package"));
    }

    @Test
    void pluginXmlNamesAClassThatIsInTheBundle() throws IOException {
        assertNotNull(jar.getEntry("plugin.xml"));
        String pluginXml;
        try (InputStream in = jar.getInputStream(jar.getEntry("plugin.xml"))) {
            pluginXml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertTrue(pluginXml.contains("edu.stanford.protege.kgcl.ApplyKgclAction"));
        assertNotNull(jar.getEntry("edu/stanford/protege/kgcl/ApplyKgclAction.class"));
    }
}
