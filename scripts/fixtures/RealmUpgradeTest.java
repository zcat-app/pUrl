package crypto.crab.app.purl.model;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.File;
import io.realm.Realm;
import io.realm.RealmConfiguration;

public class RealmUpgradeTest {
    @Test public void generateLegacyFixture() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        RealmConfiguration config = new RealmConfiguration.Builder().name("p005-seed.realm")
                .schemaVersion(1).allowWritesOnUiThread(true).build();
        Realm.deleteRealm(config);
        try (Realm realm = Realm.getInstance(config)) {
            realm.executeTransaction(db -> {
                UrlRecord record = new UrlRecord();
                record.url = "https://example.invalid/saved?q=%C4%8D#section";
                record.name = "Příliš žluťoučký";
                record.topic = "Legacy fixture";
                record.description = "Saved before dependency upgrade";
                record.timestamp = 123456789L;
                db.copyToRealm(record);
                UrlRecord nullable = new UrlRecord();
                nullable.url = "https://example.invalid/nullable";
                nullable.name = "Nullable fields";
                nullable.timestamp = 987654321L;
                db.copyToRealm(nullable);
            });
            org.junit.Assert.assertEquals("Příliš žluťoučký", realm.copyFromRealm(
                    realm.where(UrlRecord.class).equalTo("url", "https://example.invalid/saved?q=%C4%8D#section").findFirst()).name);
            File export = new File(context.getFilesDir(), "realm-10.15.1.realm");
            if (export.exists()) export.delete();
            realm.writeCopyTo(export);
            // Synthetic fixture only; Gradle may uninstall the test app on completion.
            System.out.println("REALM_FIXTURE_BASE64=" + android.util.Base64.encodeToString(
                    java.nio.file.Files.readAllBytes(export.toPath()), android.util.Base64.NO_WRAP));
        } finally { Realm.deleteRealm(config); }
    }
}
