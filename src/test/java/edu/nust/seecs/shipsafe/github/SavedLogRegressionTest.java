package edu.nust.seecs.shipsafe.github;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SavedLogRegressionTest {
    @Test
    void fixtureCannotEscapeDirectory(@TempDir Path root) throws Exception {
        Path fixtures = Files.createDirectory(root.resolve("fixtures"));
        Files.writeString(root.resolve("private.log"), "Connection reset");
        var event = new SavedLogFailureSource(fixtures).load("owner/repo", "1", "../private.log");
        assertEquals("unknown", event.kind());
    }
}
