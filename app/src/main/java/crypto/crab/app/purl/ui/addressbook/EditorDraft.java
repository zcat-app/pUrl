package crypto.crab.app.purl.ui.addressbook;

import android.os.Bundle;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Only the editor strings can grow unbounded. Keep ordinary snapshots portable,
 * and never send a large parcel or persist a private draft to the filesystem. */
final class EditorDraft {
    private static final String[] FIELDS = {"bookmark.originalUrl", "bookmark.originalName", "bookmark.legacyTopic",
            "bookmark.baselineName", "bookmark.baselineUrl", "bookmark.baselineTopic", "bookmark.baselineNote",
            "bookmark.name", "bookmark.topic", "bookmark.url", "bookmark.description", "bookmark.conflictUrl"};
    private static final int MAX_BYTES = 256 * 1024;
    private static final int MAX_PACK_UNITS = 1024 * 1024;
    private static final String PACKED = "bookmark.packed", OWNER = "bookmark.owner";
    private Bundle retained;
    private String owner;

    void save(Bundle state, Bundle draft) {
        retained = null;
        owner = null;
        long units = 0;
        for (String key : FIELDS) {
            String value = draft.getString(key);
            if (value != null) units += value.length();
        }
        if (units <= MAX_BYTES / 2) {
            state.putAll(draft);
            return;
        }

        // These are transfer budgets, never input limits. Preserve unpaired code
        // units too, so a refused malformed draft can still be corrected.
        Bundle strings = new Bundle();
        for (String key : FIELDS) {
            strings.putString(key, draft.getString(key));
            draft.remove(key);
        }
        state.putAll(draft);
        byte[] packed = units <= MAX_PACK_UNITS ? pack(strings) : null;
        if (packed != null) state.putByteArray(PACKED, packed);
        else {
            retained = strings;
            owner = UUID.randomUUID().toString();
            state.putString(OWNER, owner);
        }
    }

    Bundle restore(Bundle state) {
        if (!state.containsKey(PACKED) && !state.containsKey(OWNER)) return state;
        Bundle strings = state.containsKey(PACKED) ? unpack(state.getByteArray(PACKED))
                : owner != null && owner.equals(state.getString(OWNER)) ? retained : null;
        if (strings == null) return null;
        Bundle result = new Bundle(state);
        result.putAll(strings);
        return result;
    }

    private static byte[] pack(Bundle strings) {
        var bytes = new ByteArrayOutputStream();
        var codec = new Deflater(Deflater.BEST_SPEED);
        try (var output = new DataOutputStream(new DeflaterOutputStream(bytes, codec))) {
            for (String key : FIELDS) {
                String value = strings.getString(key);
                output.writeInt(value == null ? -1 : value.length());
                if (value != null) {
                    for (int i = 0; i < value.length(); i += 4096) {
                        output.writeChars(value.substring(i, Math.min(i + 4096, value.length())));
                        if (bytes.size() > MAX_BYTES) return null;
                    }
                }
            }
        } catch (IOException failure) {
            return null;
        } finally {
            codec.end();
        }
        return bytes.size() <= MAX_BYTES ? bytes.toByteArray() : null;
    }

    private static Bundle unpack(byte[] packed) {
        if (packed == null || packed.length > MAX_BYTES) return null;
        try (var input = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(packed)))) {
            Bundle result = new Bundle();
            int remaining = MAX_PACK_UNITS;
            for (String key : FIELDS) {
                int count = input.readInt();
                if (count < -1 || count > remaining) return null;
                if (count == -1) continue;
                remaining -= count;
                char[] chars = new char[count];
                for (int i = 0; i < count; i++) chars[i] = input.readChar();
                result.putString(key, new String(chars));
            }
            return input.read() == -1 ? result : null;
        } catch (IOException failure) {
            return null;
        }
    }
}
