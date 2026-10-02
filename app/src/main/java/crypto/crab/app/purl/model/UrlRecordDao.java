package crypto.crab.app.purl.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.realm.Realm;
import io.realm.RealmObject;
import io.realm.RealmQuery;
import io.realm.RealmResults;

/**
 * DAO to interact with {@link UrlRecord} DB records.
 */
public class UrlRecordDao  {

    public static void updateOrCreate(final UrlRecord urlRecord) {
        final Realm realm = Realm.getDefaultInstance();
        try {
            realm.executeTransaction(
                    realm1 -> realm1.copyToRealmOrUpdate(urlRecord)
            );
        } finally {
            realm.close();
        }
    }

    public static UrlRecord findByUrl(String url) {
        final Realm realm = Realm.getDefaultInstance();
        RealmObject realmResult = realm.where(UrlRecord.class)
                .equalTo("url", url).findFirst();

        UrlRecord result = realmResult == null? null : (UrlRecord) realm.copyFromRealm(realmResult);
        realm.close();
        return result;
    }

    public static List<String> findAllTopics() {
        final Realm realm = Realm.getDefaultInstance();
        RealmResults<UrlRecord> results = realm.where(UrlRecord.class)
                .distinct("topic")
                .findAll();

        if (results == null || results.isEmpty()) {
            realm.close();
            return new ArrayList<>();
        }

        final var topics = results.stream()
                .map(urlRecord -> urlRecord.topic)
                .sorted(Comparator.nullsFirst(Comparator.comparing(String::toLowerCase)))
                .collect(Collectors.toList());
        realm.close();

        return topics;
    }

    public static List<UrlRecord> findAllByTopics(Set<String> topics) {
        if (topics.isEmpty()) {
            return new ArrayList<>();
        }

        final var realm = Realm.getDefaultInstance();
        RealmQuery<UrlRecord> realmQuery = realm.where(UrlRecord.class);
        if (!topics.isEmpty()) {
            realmQuery.in("topic", topics.toArray(new String[topics.size()]));
        }

        final var realmResults = realmQuery.findAll();
        List<UrlRecord> result = realmResults==null? null : realm.copyFromRealm(realmResults);
        realm.close();
        return result;
    }

    public static void deleteAddress(final String url) {
        final Realm realm = Realm.getDefaultInstance();
        try {
            realm.executeTransaction(new Realm.Transaction() {
                @Override
                public void execute(Realm realm) {
                    RealmResults<UrlRecord> rows = realm.where(UrlRecord.class)
                            .equalTo("url", url).findAll();
                    rows.deleteAllFromRealm();
                }
            });
        } finally {
            realm.close();
        }
    }

}
