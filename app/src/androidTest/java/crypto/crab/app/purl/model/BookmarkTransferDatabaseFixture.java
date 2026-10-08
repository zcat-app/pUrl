package crypto.crab.app.purl.model;

import java.io.File;
import io.realm.RealmConfiguration;

/** Test-only access to the production configuration; no duplicated schema policy. */
public final class BookmarkTransferDatabaseFixture {
    public static RealmConfiguration configuration(File directory, String name) {
        return AddressBookDatabase.configuration(directory, name);
    }
    private BookmarkTransferDatabaseFixture() { }
}
