package ru.kamenev.db.registry;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

public class DatabaseRegistryAutodiscoverTest {
    @Test
    void autodiscoverLoadsExistingDbDirectories() throws IOException {
        Path root = Files.createTempDirectory("dbroot");
        Files.createDirectories(root.resolve("one"));
        Files.createDirectories(root.resolve("two"));
        DatabaseRegistry reg = new DatabaseRegistry(root.toString(), false);
        assertThat(reg.resolve("one")).isPresent();
        assertThat(reg.resolve("two")).isPresent();
    }
}


