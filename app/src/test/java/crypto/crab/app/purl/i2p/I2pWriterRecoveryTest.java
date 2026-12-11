package crypto.crab.app.purl.i2p;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

/** Policy decisions only; fake observations do not establish actual Android retirement/confinement. */
public class I2pWriterRecoveryTest {
    private static final String BOOT = "12345678-1234-1234-1234-123456789abc";
    private static final String NEXT_BOOT = "22345678-1234-1234-1234-123456789abc";
    private static I2pWriterRecord record() throws IOException {
        return new I2pWriterRecord(BOOT, 10123, 4321, 987654321,
                "1234567890abcdef1234567890abcdef", "abcdef1234567890abcdef1234567890", 253, 7654321);
    }
    private static final class Observation implements I2pWriterRecovery.Observations {
        String first = BOOT, last = BOOT;
        boolean confined = true, unavailableKernel, unavailableBoot;
        I2pWriterRecovery.KernelProcess kernel = I2pWriterRecovery.KernelProcess.absent();
        int gates, boots, probes;
        I2pWriterRecord probed;
        @Override public void requireConfinement() throws IOException {
            gates++;
            if (!confined) throw new IOException("Missing actual confinement gate");
        }
        @Override public String boot() throws IOException {
            if (unavailableBoot) throw new IOException("Boot observation failed");
            return ++boots == 1 ? first : last;
        }
        @Override public I2pWriterRecovery.KernelProcess kernel(I2pWriterRecord record) throws IOException {
            probes++; probed = record;
            if (unavailableKernel) throw new IOException("Original incarnation unavailable or reused");
            return kernel;
        }
    }
    private static I2pWriterRecovery.Boundary require(Observation facts) throws IOException {
        return I2pWriterRecovery.require(record(), 10123, 10123, 253, 7654321, facts);
    }

    @Test public void sameBootRequiresConfinementAndExactOriginalKernelObservation() throws Exception {
        final var facts = new Observation();
        assertEquals(I2pWriterRecovery.Boundary.CONFINED_SAME_BOOT_KERNEL_RETIREMENT, require(facts));
        assertEquals(1, facts.gates); assertEquals(2, facts.boots); assertEquals(1, facts.probes);
        assertTrue(facts.probed.matches(BOOT, 10123, 4321, 987654321,
                "1234567890abcdef1234567890abcdef", "abcdef1234567890abcdef1234567890", 253, 7654321));
    }

    @Test public void liveSameBootWriterRefuses() throws Exception {
        final var facts = new Observation(); facts.kernel = I2pWriterRecovery.KernelProcess.present(4321, 10123, 987654321);
        assertThrows(IOException.class, () -> require(facts));
        assertEquals(1, facts.probes); assertEquals(1, facts.boots);
    }

    @Test public void kernelReadFailureRefusesButPositiveDifferentIncarnationExcludesOldWriter() throws Exception {
        final var facts = new Observation(); facts.unavailableKernel = true;
        assertThrows(IOException.class, () -> require(facts));
        assertEquals(1, facts.probes);
        for (final var observed : new I2pWriterRecovery.KernelProcess[]{
                I2pWriterRecovery.KernelProcess.present(4321, 10123, 987654322),
                I2pWriterRecovery.KernelProcess.present(4321, 10124, 987654321),
                I2pWriterRecovery.KernelProcess.foreign(4321)}) {
            final var reused = new Observation(); reused.kernel = observed;
            assertEquals(I2pWriterRecovery.Boundary.CONFINED_SAME_BOOT_KERNEL_RETIREMENT, require(reused));
            assertEquals(1, reused.probes);
        }
        final var wrongForeign = new Observation(); wrongForeign.kernel = I2pWriterRecovery.KernelProcess.foreign(4322);
        assertThrows(IOException.class, () -> require(wrongForeign));
        final var wrong = new Observation(); wrong.kernel = I2pWriterRecovery.KernelProcess.present(4322, 10123, 987654322);
        assertThrows(IOException.class, () -> require(wrong));
        final var missing = new Observation(); missing.kernel = null;
        assertThrows(IOException.class, () -> require(missing));
    }

    @Test public void changedBootDoesNotProbeUnrelatedOldNumericPid() throws Exception {
        final var facts = new Observation(); facts.first = facts.last = NEXT_BOOT;
        facts.unavailableKernel = true;
        assertEquals(I2pWriterRecovery.Boundary.CHANGED_KERNEL_BOOT, require(facts));
        assertEquals(1, facts.gates); assertEquals(2, facts.boots); assertEquals(0, facts.probes);
    }

    @Test public void selectedRuntimeVersionsMatchThePackagedDependencies() {
        assertTrue(I2pRunAdmission.hasPinnedVersions());
    }

    @Test public void bothBoundariesRefuseWithoutConfinementBeforeAnyKernelRead() {
        assertEquals(I2pRunAdmission.Refusal.UNSUPPORTED_ANDROID_RUNTIME, I2pRunAdmission.firstMissing());
        assertThrows(IOException.class, I2pRunAdmission::requireWriterConfinement);
        assertThrows(IOException.class, I2pRunAdmission::requireAvailable);
        for (final var boot : new String[]{BOOT, NEXT_BOOT}) {
            final var facts = new Observation(); facts.first = facts.last = boot; facts.confined = false;
            assertThrows(IOException.class, () -> require(facts));
            assertEquals(1, facts.gates); assertEquals(0, facts.boots); assertEquals(0, facts.probes);
        }
    }

    @Test public void changedBootStillRequiresStrictUidAndRootIdentity() throws Exception {
        for (final var values : new long[][]{{10124, 10123, 253, 7654321}, {10123, 10124, 253, 7654321},
                {10123, 10123, 254, 7654321}, {10123, 10123, 253, 7654322}}) {
            final var facts = new Observation(); facts.first = facts.last = NEXT_BOOT;
            assertThrows(IOException.class, () -> I2pWriterRecovery.require(record(), (int)values[0], (int)values[1], values[2], values[3], facts));
            assertEquals(1, facts.gates); assertEquals(0, facts.boots); assertEquals(0, facts.probes);
        }
        assertThrows(IOException.class, () -> I2pWriterRecovery.require(null, 10123, 10123, 253, 7654321, new Observation()));
        assertThrows(IOException.class, () -> I2pWriterRecovery.require(record(), 10123, 10123, 253, 7654321, null));
    }

    @Test public void missingMalformedOrFailedBootReadsRefuse() {
        for (final var boot : new String[]{null, "", "unknown", NEXT_BOOT.toUpperCase()}) {
            final var facts = new Observation(); facts.first = facts.last = boot;
            assertThrows(IOException.class, () -> require(facts)); assertEquals(0, facts.probes);
        }
        final var facts = new Observation(); facts.unavailableBoot = true;
        assertThrows(IOException.class, () -> require(facts)); assertEquals(0, facts.probes);
    }

    @Test public void bootChangeDuringEitherBoundaryRefuses() {
        for (final var boot : new String[]{BOOT, NEXT_BOOT}) {
            final var facts = new Observation(); facts.first = boot; facts.last = "32345678-1234-1234-1234-123456789abc";
            assertThrows(IOException.class, () -> require(facts)); assertEquals(2, facts.boots);
        }
    }

    @Test public void unsupportedDurablePolicyCannotBecomeRecoveryProvenance() throws Exception {
        final var encoded = new String(record().encode(), StandardCharsets.US_ASCII)
                .replace(I2pWriterRecord.POLICY, "CLOEXEC-ONLY").getBytes(StandardCharsets.US_ASCII);
        final var facts = new Observation(); facts.first = facts.last = NEXT_BOOT;
        assertThrows(IOException.class, () -> I2pWriterRecovery.require(I2pWriterRecord.decode(encoded), 10123, 10123, 253, 7654321, facts));
        assertEquals(0, facts.gates); assertEquals(0, facts.boots); assertEquals(0, facts.probes);
    }
}
