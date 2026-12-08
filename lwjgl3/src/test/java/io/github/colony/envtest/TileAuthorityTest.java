package io.github.colony.envtest;

import io.github.colony.environment.EnvironmentTile;
import io.github.colony.environment.MockWorldGrid;
import io.github.colony.organism.tree.TreeNode;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class TileAuthorityTest {

    private EnvironmentTile[][] grid() {
        return new EnvironmentTile[][]{{new EnvironmentTile()}, {new EnvironmentTile()}};
    }

    @Disabled("TODO")
    @Test void placeNodeTwiceFails() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        TreeNode a = null, b = null;   // заглушки: можно Mockito или простой тестовый TreeNode
        // В реальном тесте — простой фейковый TreeNode или Mockito.mock
        // assertTrue(auth.tryPlaceNode(0, 0, a));
        // assertFalse(auth.tryPlaceNode(0, 0, b));
    }

    @Disabled("TODO")
    @Test void releaseWrongNodeThrows() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        // assertThrows(IllegalStateException.class, () -> auth.releaseNode(0, 0, чужой));
    }

    @Test void seedsLimitEnforced() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        for (int i = 0; i < EnvironmentTile.MAX_SEEDS_PER_TILE; i++) {
            assertTrue(world.authority().tryAddSeed(0, 0));
        }
        assertFalse(world.authority().tryAddSeed(0, 0));
    }

    @Test void removeSeedAtZeroThrows() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        assertThrows(IllegalStateException.class, () -> world.authority().removeSeed(0, 0));
    }

    @Disabled("TODO")
    @Test void placeOutsideGridFails() {
        MockWorldGrid world = new MockWorldGrid(1, 1);
        // assertFalse(auth.tryPlaceNode(-1, 0, mockNode));
        // assertFalse(auth.tryPlaceNode(0, 99, mockNode));
    }

    @Test void noDirectOccupantMutationOutsideAuthority() throws Exception {
        Path src = Paths.get("src/main/java");
        try (Stream<Path> files = Files.walk(src)) {
            files.filter(p -> p.toString().endsWith(".java"))
                .filter(p -> !p.getFileName().toString().equals("EnvironmentTile.java"))
                .filter(p -> !p.getFileName().toString().equals("TileAuthority.java"))
                .forEach(p -> {
                    String content = null;
                    try {
                        content = new String(Files.readAllBytes(p));
                    } catch (IOException e) {
                        throw new java.nio.file.InvalidPathException(p.toString(), e.getMessage());
                    }
                    assertFalse(content.contains(".occupantNode ="), p + " mutates occupantNode");
                    assertFalse(content.contains(".occupantLeaf ="), p + " mutates occupantLeaf");
                    assertFalse(content.contains(".occupantFruit ="), p + " mutates occupantFruit");
                    assertFalse(content.contains(".incrementSeedsCount"), p + " calls incrementSeedsCount");
                    assertFalse(content.contains(".decrementSeedsCount"), p + " calls decrementSeedsCount");
                });
        }
    }
}
