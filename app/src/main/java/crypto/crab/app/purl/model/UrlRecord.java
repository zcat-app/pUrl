package crypto.crab.app.purl.model;

import io.realm.RealmObject;
import io.realm.annotations.Index;
import io.realm.annotations.PrimaryKey;

/**
 * DB entity for 'bookmarked' URL
 */
public class UrlRecord extends RealmObject {

    @PrimaryKey
    public String url;

    public String name;

    @Index
    public String topic; //optional

    public String description; //optional

    public long timestamp;

}
