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
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import crypto.crab.app.purl.nym.NymRequesterPolicy.Confirmation;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Profile;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Provider;
import crypto.crab.app.purl.nym.NymRequesterPolicy.Resolver;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Main-process defaults only. Neither reading nor saving grants a generation. */
final class NymDnsPreferences {
    private static final String LEGACY_EXIT = "APP_NYM_DEFAULT_REQUESTER";
    private static final Choice INVALID = new Choice(null, "");

    /** Null requester denotes Automatic. A missing provider and custom endpoint means invalid. */
    record Choice(Provider provider, String requester, NymCustomDns custom) {
        Choice(Provider provider, String requester) { this(provider, requester, null); }

        Choice {
            if (provider != null && custom != null) throw new IllegalArgumentException("Ambiguous DNS choice");
        }

        boolean available(NymRequesterPolicy policy) {
            if (custom != null) return policy.customExits().stream()
                    .anyMatch(exit -> requester == null || requester.equals(exit.requester()));
            var mode = Resolver.managed(provider);
            return (requester == null ? policy.select(mode) : policy.select(mode, requester)) != null;
        }

        /** Select once for display. Only matchesConfirmation may revalidate the displayed choice. */
        Confirmation confirm(NymRequesterPolicy policy) {
            if (custom == null) {
                var preset = chooseForStart(policy);
                return preset == null ? null : new Confirmation(preset, null);
            }
            var exits = policy.customExits();
            if (exits.isEmpty()) return null;
            var exit = requester == null ? exits.get(ThreadLocalRandom.current().nextInt(exits.size()))
                    : exits.stream().filter(p -> requester.equals(p.requester())).findFirst().orElse(null);
            return exit == null ? null : new Confirmation(exit, custom);
        }

        boolean matchesConfirmation(NymRequesterPolicy policy, Confirmation shown) {
            if (shown == null || !java.util.Objects.equals(custom, shown.custom())) return false;
            if (custom == null) return matches(policy, shown.profile());
            var exit = shown.profile();
            return policy.current(exit) && exit.resolver().provider != null
                    && (requester == null || requester.equals(exit.requester()));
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
            int version = input.readUnsignedByte();
            if (version != 1 && version != 2) return INVALID;
            var provider = version == 1 ? Provider.valueOf(input.readUTF()) : null;
            var custom = version == 2 ? NymCustomDns.parse(input.readUTF(), input.readUTF()) : null;
            if (version == 2 && custom == null) return INVALID;
            var exit = switch (input.readUnsignedByte()) {
                case 0 -> (String) null;
                case 1 -> input.readUTF();
                default -> throw new IOException("Invalid exit mode");
            };
            return input.read() == -1 ? new Choice(provider, exit, custom) : INVALID;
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
                    if (candidate.custom() == null) {
                        output.writeByte(1);
                        output.writeUTF(candidate.provider().name());
                    } else {
                        output.writeByte(2);
                        output.writeUTF(candidate.custom().endpoint().toString());
                        output.writeUTF(candidate.custom().numeric());
                    }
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
