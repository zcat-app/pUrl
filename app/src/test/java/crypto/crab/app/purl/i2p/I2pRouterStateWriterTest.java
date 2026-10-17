package crypto.crab.app.purl.i2p;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

/** Pure state/lease sequencing; not Android FD confinement or the actual private Lease's IO. */
public class I2pRouterStateWriterTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    private static final class TestWriter implements I2pRouterState.Writer {
        final Path root;
        int checks, refuseAt;
        TestWriter(Path root) { this.root = root; }
        @Override public Path root() { return root; }
        @Override public boolean fresh() { return true; }
        @Override public void requireCurrent() throws IOException {
            if (++checks == refuseAt) throw new IOException("Test lease revoked");
        }
    }
    private TestWriter fresh() throws Exception {
        final var root = temporary.newFolder().toPath().resolve("i2p-router-v1");
        Files.createDirectory(root);
        final var record = new I2pWriterRecord("12345678-1234-1234-1234-123456789abc", 10123, 4321, 987654321,
                "1234567890abcdef1234567890abcdef", "abcdef1234567890abcdef1234567890", 253, 7654321);
        Files.write(root.resolve("writer-v1"), record.encode());
        return new TestWriter(root);
    }
    private static Set<String> names(Path root) throws Exception {
        try (final var children = Files.list(root)) { return children.map(p -> p.getFileName().toString()).collect(Collectors.toSet()); }
    }

    @Test public void missingLeaseCannotCreateState() throws Exception {
        final var base = temporary.newFolder().toPath();
        assertThrows(IOException.class, () -> I2pRouterState.admitOwned(base, null));
        assertTrue(names(base).isEmpty());
    }

    @Test public void leaseIsRecheckedBeforeFirstAuthorityWrite() throws Exception {
        for (int failure : new int[]{1, 2}) {
            final var writer = fresh(); final var record = Files.readAllBytes(writer.root.resolve("writer-v1"));
            writer.refuseAt = failure;
            assertThrows(IOException.class, () -> I2pRouterState.admitOwned(writer.root.getParent(), writer));
            assertEquals(failure, writer.checks);
            assertEquals(Set.of("writer-v1"), names(writer.root));
            assertArrayEquals(record, Files.readAllBytes(writer.root.resolve("writer-v1")));
        }
    }

    @Test public void differentRootLeaseRefusesWithoutWriting() throws Exception {
        final var writer = fresh(); final var unrelated = temporary.newFolder().toPath();
        assertThrows(IOException.class, () -> I2pRouterState.admitOwned(unrelated, writer));
        assertEquals(Set.of("writer-v1"), names(writer.root)); assertTrue(names(unrelated).isEmpty());
    }

    @Test public void interruptedFreshRootCannotBecomeInitialIdentity() throws Exception {
        for (final var unexpected : new String[]{"enrollment.intent", "router.config", "router.keys.dat", "writer-v1.next"}) {
            final var writer = fresh(); final var bytes = new byte[]{42, 19};
            Files.write(writer.root.resolve(unexpected), bytes);
            assertThrows(IOException.class, () -> I2pRouterState.admitOwned(writer.root.getParent(), writer));
            assertEquals(Set.of("writer-v1", unexpected), names(writer.root));
            assertArrayEquals(bytes, Files.readAllBytes(writer.root.resolve(unexpected)));
        }
    }

    @Test public void initialAuthorityFollowsLeaseAndPreservesItsRecord() throws Exception {
        final var writer = fresh(); final var record = Files.readAllBytes(writer.root.resolve("writer-v1"));
        final var state = I2pRouterState.admitOwned(writer.root.getParent(), writer);
        assertTrue(state.initializing); assertEquals(2, writer.checks);
        assertEquals(Set.of("writer-v1", "enrollment.intent", "router.config", "clients.config", "hosts.txt", "tmp"), names(writer.root));
        assertArrayEquals(I2pRouterPolicy.initialConfig(), Files.readAllBytes(writer.root.resolve("router.config")));
        assertArrayEquals(record, Files.readAllBytes(writer.root.resolve("writer-v1")));
        final var intent = Files.readAllBytes(writer.root.resolve("enrollment.intent"));
        assertThrows(IOException.class, () -> I2pRouterState.admitOwned(writer.root.getParent(), writer));
        assertArrayEquals(intent, Files.readAllBytes(writer.root.resolve("enrollment.intent")));
        assertArrayEquals(record, Files.readAllBytes(writer.root.resolve("writer-v1")));
    }
}
