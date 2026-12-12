package crypto.crab.app.purl.nym;

import android.content.Context;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Supplier;

import crypto.crab.app.purl.nym.NymRequesterPolicy.Profile;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Provider;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Resolver;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Main-process defaults only. Neither reading nor saving grants a generation. */
final class NymDnsPreferences {
    private static final String LEGACY_EXIT = "APP_NYM_DEFAULT_REQUESTER";
    private static final Choice INVALID = new Choice(null, "");

    /** Only null requester denotes Automatic. Null provider denotes an unreadable record. */
    record Choice(Provider provider, String requester) {
        boolean available(NymRequesterPolicy policy) {
            var mode = Resolver.managed(provider);
            return (requester == null ? policy.select(mode) : policy.select(mode, requester)) != null;
        }

        Profile chooseForStart(NymRequesterPolicy policy) {
            var mode = Resolver.managed(provider);
            return requester == null ? policy.chooseForStart(mode) : policy.select(mode, requester);
        }

        boolean matches(NymRequesterPolicy policy, Profile shown) {
            return shown != null && provider != null && shown.resolver().provider == provider
                    && (requester == null || requester.equals(shown.requester()))
                    && policy.select(shown.resolver(), shown.requester()) == shown;
        }
    }

    enum Result { SAVED, CHANGED, UNAVAILABLE, FAILED }

    private final Path file;
    private final Supplier<String> legacyExit;
    private final NymRequesterPolicy policy;

    static NymDnsPreferences from(Context context) {
        return new NymDnsPreferences(context.getNoBackupFilesDir().toPath().resolve("nym-dns-v1"),
                () -> SharedPreferencesUtils.getSharedPreferences(context).getString(LEGACY_EXIT, null),
                NymRequesterPolicy.PRODUCTION);
    }

    NymDnsPreferences(Path file, Supplier<String> legacyExit, NymRequesterPolicy policy) {
        this.file = file;
        this.legacyExit = legacyExit;
        this.policy = policy;
    }

    Choice read() {
        try (var input = new DataInputStream(Files.newInputStream(file))) {
            if (input.readUnsignedByte() != 1) return INVALID;
            var provider = Provider.valueOf(input.readUTF());
            var exit = switch (input.readUnsignedByte()) {
                case 0 -> (String) null;
                case 1 -> input.readUTF();
                default -> throw new IOException("Invalid exit mode");
            };
            return input.read() == -1 ? new Choice(provider, exit) : INVALID;
        } catch (NoSuchFileException absent) {
            try {
                return new Choice(NymRequesterPolicy.DEFAULT_RESOLVER.provider, legacyExit.get());
            } catch (RuntimeException unreadable) {
                return INVALID;
            }
        } catch (IOException | RuntimeException unreadable) {
            return INVALID;
        }
    }

    /** Serialize both entry points. Only an explicit Save replaces the legacy choice. */
    Result save(Choice expected, Choice candidate) {
        synchronized (NymDnsPreferences.class) {
            if (!read().equals(expected)) return Result.CHANGED;
            if (!candidate.available(policy)) return Result.UNAVAILABLE;
            var pending = file.resolveSibling(file.getFileName() + ".pending");
            try {
                try (var stream = new FileOutputStream(pending.toFile());
                     var output = new DataOutputStream(stream)) {
                    output.writeByte(1);
                    output.writeUTF(candidate.provider().name());
                    output.writeByte(candidate.requester() == null ? 0 : 1);
                    if (candidate.requester() != null) output.writeUTF(candidate.requester());
                    output.flush();
                    stream.getFD().sync();
                }
                if (Thread.currentThread().isInterrupted()) return Result.FAILED;
                if (!candidate.available(policy)) return Result.UNAVAILABLE;
                Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE);
                return Result.SAVED;
            } catch (IOException | RuntimeException failure) {
                return Result.FAILED;
            } finally {
                try { Files.deleteIfExists(pending); }
                catch (IOException | RuntimeException ignored) { /* Staging never authorizes a choice. */ }
            }
        }
    }
}
