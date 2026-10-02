package crypto.crab.app.purl.model;

import static org.junit.Assert.*;

import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import io.realm.Realm;
import io.realm.RealmConfiguration;

/** Opens a real file produced by Realm 10.15.1, without a destructive fallback. */
public class RealmUpgradeTest {
    @Test public void legacyRecordsSurviveUpgradeAndReopen() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var config = new RealmConfiguration.Builder().name("upgrade-test.realm")
                .schemaVersion(1).allowWritesOnUiThread(true).build();
        Realm.deleteRealm(config);
        try {
            try (var input = instrumentation.getContext().getAssets().open("realm-10.15.1.realm")) {
                Files.copy(input, new File(config.getPath()).toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            try (Realm realm = Realm.getInstance(config)) {
                assertEquals(2, realm.where(UrlRecord.class).count());
                var record = realm.where(UrlRecord.class)
                        .equalTo("url", "https://example.invalid/saved?q=%C4%8D#section").findFirst();
                assertNotNull(record);
                record = realm.copyFromRealm(record);
                assertEquals("Příliš žluťoučký", record.name);
                assertEquals("Legacy fixture", record.topic);
                assertEquals("Saved before dependency upgrade", record.description);
                assertEquals(123456789L, record.timestamp);
                var nullable = realm.where(UrlRecord.class)
                        .equalTo("url", "https://example.invalid/nullable").findFirst();
                assertNotNull(nullable);
                nullable = realm.copyFromRealm(nullable);
                assertEquals("Nullable fields", nullable.name);
                assertNull(nullable.topic);
                assertNull(nullable.description);
                assertEquals(987654321L, nullable.timestamp);
                assertFalse(record.isManaged());
                record.description = "Updated after upgrade";
                var updated = record;
                realm.executeTransaction(db -> db.copyToRealmOrUpdate(updated));
            }
            try (Realm reopened = Realm.getInstance(config)) {
                assertEquals(2, reopened.where(UrlRecord.class).count());
                assertEquals("Updated after upgrade", reopened.copyFromRealm(reopened.where(UrlRecord.class)
                        .equalTo("topic", "Legacy fixture").findFirst()).description);
            }
        } finally { Realm.deleteRealm(config); }
    }
}
