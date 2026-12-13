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
public final class WebDnsPreferences {
    private static final String LEGACY_EXIT = "APP_NYM_DEFAULT_REQUESTER";
    private static final Choice INVALID = new Choice(null, "");

    /** Null requester denotes Automatic. A missing provider and custom endpoint means invalid. */
    record Choice(Provider provider, String requester, NymCustomDns custom, NymCustomDns retained,
                  boolean originalDefaults) {
        Choice(Provider provider, String requester) { this(provider, requester, null); }
        Choice(Provider provider, String requester, NymCustomDns custom) {
            this(provider, requester, custom, null, false);
        }

        static Choice defaults(String requester) {
            return new Choice(NymRequesterPolicy.DEFAULT_RESOLVER.provider, requester, null, null, true);
        }

        Choice withExit(String exit) {
            return new Choice(provider, exit, custom, retained, originalDefaults);
        }

        java.util.List<Profile> exits(NymRequesterPolicy policy) {
            return custom == null ? policy.eligibleProfiles(Resolver.managed(provider)) : policy.customExits();
        }

        Profile exactExit(NymRequesterPolicy policy) {
            return requester == null ? null : exits(policy).stream()
                    .filter(exit -> exit.requester().equals(requester)).findFirst().orElse(null);
        }

        boolean directAvailable() {
            return originalDefaults || custom != null || provider != null && DIRECT_PRESETS.contains(provider);
        }

        Choice {
            if ((provider == null ? retained != null : custom != null)
                    || originalDefaults && provider != NymRequesterPolicy.DEFAULT_RESOLVER.provider)
                throw new IllegalArgumentException("Ambiguous DNS choice");
        }

        /** For editing or explicit reselection only. No exit, confirmation or route is retained here. */
        NymCustomDns savedCustom() { return custom == null ? retained : custom; }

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

    // Add a preset only after independent Direct route evidence. Nym receipts never qualify Direct.
    private static final java.util.Set<Provider> DIRECT_PRESETS = java.util.Set.of(Provider.QUAD9_SECURE,
            Provider.CLOUDFLARE_STANDARD, Provider.GOOGLE_PUBLIC);

    /** A visit keeps only its active resolver, never the saved exit or inactive custom entry. */
    public static final class Direct {
        private final boolean original;
        private final okhttp3.HttpUrl endpoint;
        private final byte[] address;

        private Direct(Choice choice) {
            original = choice.originalDefaults();
            if (original || !choice.directAvailable()) {
                endpoint = null;
                address = null;
            } else {
                endpoint = choice.custom() == null ? choice.provider().endpoint : choice.custom().endpoint();
                address = choice.custom() == null ? choice.provider().bootstrap() : choice.custom().bootstrap();
            }
        }

        public boolean original() { return original; }
        public boolean available() { return original || endpoint != null; }
        public String host() { return endpoint == null ? null : endpoint.host(); }
        public byte[] bootstrap() { return address == null ? null : address.clone(); }
        public crypto.crab.app.purl.ui.web.NativeRouteConnector.NymResolver resolver() {
            if (endpoint == null) throw new IllegalStateException("No managed resolver");
            return new NymDohResolver(endpoint);
        }
    }

    public static Direct originalDirect() { return new Direct(Choice.defaults(null)); }

    public static Direct direct(Context context) { return new Direct(from(context).read()); }

    enum Result { SAVED, CHANGED, UNAVAILABLE, FAILED }

    private final Path file;
    private final Supplier<String> legacyExit;
    private final NymRequesterPolicy policy;

    static WebDnsPreferences from(Context context) {
        return new WebDnsPreferences(context.getNoBackupFilesDir().toPath().resolve("nym-dns-v1"),
                () -> SharedPreferencesUtils.getSharedPreferences(context).getString(LEGACY_EXIT, null),
                NymRequesterPolicy.PRODUCTION);
    }

    WebDnsPreferences(Path file, Supplier<String> legacyExit, NymRequesterPolicy policy) {
        this.file = file;
        this.legacyExit = legacyExit;
        this.policy = policy;
    }

    NymRequesterPolicy policy() { return policy; }

    Choice read() {
        try (var input = new DataInputStream(Files.newInputStream(file))) {
            int version = input.readUnsignedByte();
            // 1 = preset only, 2 = active custom, 3 = preset plus inactive custom.
            // 4 and 5 restore the original per-route defaults, without or with an inactive custom.
            if (version < 1 || version > 5) return INVALID;
            boolean original = version >= 4;
            var provider = original ? NymRequesterPolicy.DEFAULT_RESOLVER.provider
                    : version == 2 ? null : Provider.valueOf(input.readUTF());
            var entry = version == 1 || version == 4 ? null : NymCustomDns.parse(input.readUTF(), input.readUTF());
            if (version == 2 && entry == null) return INVALID;
            var exit = switch (input.readUnsignedByte()) {
                case 0 -> (String) null;
                case 1 -> input.readUTF();
                default -> throw new IOException("Invalid exit mode");
            };
            if (input.read() != -1) return INVALID;
            return version == 2 ? new Choice(null, exit, entry) : new Choice(provider, exit, null, entry, original);
        } catch (NoSuchFileException absent) {
            try {
                return Choice.defaults(legacyExit.get());
            } catch (RuntimeException unreadable) {
                // An invalid legacy Nym exit is not a DNS preference for Direct.
                return Choice.defaults("");
            }
        } catch (IOException | RuntimeException unreadable) {
            return INVALID;
        }
    }

    /** Serialize both entry points. Only an explicit Save replaces the legacy choice. */
    Result save(Choice expected, Choice candidate) {
        return save(expected, candidate, true);
    }

    /** Settings and Direct never change the exit or require it to be compatible. */
    Result saveProvider(Choice expected, Choice candidate) {
        return save(expected, candidate.withExit(expected.requester()), false);
    }

    private boolean eligible(Choice candidate, boolean requireNym) {
        if (requireNym) return candidate.available(policy);
        return candidate.directAvailable() || !candidate.exits(policy).isEmpty();
    }

    private Result save(Choice expected, Choice candidate, boolean requireNym) {
        synchronized (WebDnsPreferences.class) {
            if (!read().equals(expected)) return Result.CHANGED;
            if (!eligible(candidate, requireNym)) return Result.UNAVAILABLE;
            var pending = file.resolveSibling(file.getFileName() + ".pending");
            try {
                try (var stream = new FileOutputStream(pending.toFile());
                     var output = new DataOutputStream(stream)) {
                    // A preset Save carries forward only the last committed entry, never an edited draft.
                    var entry = candidate.custom() == null ? expected.savedCustom() : candidate.custom();
                    output.writeByte(candidate.originalDefaults() ? (entry == null ? 4 : 5)
                            : candidate.custom() != null ? 2 : entry == null ? 1 : 3);
                    if (!candidate.originalDefaults() && candidate.provider() != null)
                        output.writeUTF(candidate.provider().name());
                    if (entry != null) {
                        output.writeUTF(entry.endpoint().toString());
                        output.writeUTF(entry.numeric());
                    }
                    output.writeByte(candidate.requester() == null ? 0 : 1);
                    if (candidate.requester() != null) output.writeUTF(candidate.requester());
                    output.flush();
                    stream.getFD().sync();
                }
                if (Thread.currentThread().isInterrupted()) return Result.FAILED;
                if (!eligible(candidate, requireNym)) return Result.UNAVAILABLE;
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
