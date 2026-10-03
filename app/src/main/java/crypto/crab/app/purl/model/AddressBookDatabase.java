package crypto.crab.app.purl.model;

import java.io.File;

import io.realm.RealmConfiguration;

/** The released schema is unchanged. Unknown schemas must fail without resetting saved links. */
public final class AddressBookDatabase {
    public static RealmConfiguration configuration() {
        return configuration(null, "crypto.crab.app.purl.realm");
    }

    // Tests use the production policy with isolated database files.
    static RealmConfiguration configuration(final File directory, final String name) {
        final var builder = new RealmConfiguration.Builder().name(name)
                .schemaVersion(1).allowWritesOnUiThread(true);
        if (directory != null) builder.directory(directory);
        return builder.build();
    }

    private AddressBookDatabase() { }
}
