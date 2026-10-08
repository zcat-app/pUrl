package crypto.crab.app.purl.model;

import java.util.Objects;

import crypto.crab.app.purl.utils.BookmarkUrlValidator;

/** Immutable, unmanaged interchange value. Invalid parsed rows retain their string URL identity. */
public final class BookmarkTransferRecord {
    public final String url, name, topic, description;
    public final long timestamp;
    public final boolean valid;

    public BookmarkTransferRecord(String url, String name, String topic, String description,
                                  long timestamp, boolean typesValid) {
        this.url = url;
        this.name = name;
        this.topic = topic;
        this.description = description;
        this.timestamp = timestamp;
        valid = typesValid && BookmarkUrlValidator.isValid(url)
                && name != null && !name.trim().isEmpty();
    }

    public boolean sameFields(BookmarkTransferRecord other) {
        return Objects.equals(url, other.url) && Objects.equals(name, other.name)
                && Objects.equals(topic, other.topic) && Objects.equals(description, other.description)
                && timestamp == other.timestamp;
    }
}
