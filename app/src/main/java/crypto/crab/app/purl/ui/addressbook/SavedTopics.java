package crypto.crab.app.purl.ui.addressbook;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Null represents All in the selection. Empty represents the grouped No topic choice. */
final class SavedTopics {
    private final Set<String> live = new LinkedHashSet<>();
    private final Set<String> blankValues = new HashSet<>();

    void refresh(List<String> stored, Set<String> selected) {
        live.clear();
        blankValues.clear();
        for (final var value : stored) {
            if (value == null || value.isBlank()) blankValues.add(value);
        }
        if (!blankValues.isEmpty()) live.add("");
        for (final var value : stored) if (value != null && !value.isBlank()) live.add(value);
        if (selected.contains(null)) choose(selected, null, true);
    }

    List<String> choices(Set<String> selected) {
        final var result = new ArrayList<String>();
        if (live.isEmpty() && selected.contains(null)) return result;
        result.add(null);
        result.addAll(live);
        selected.stream().filter(t -> t != null && !live.contains(t)).sorted().forEach(result::add);
        return result;
    }

    void choose(Set<String> selected, String topic, boolean checked) {
        if (topic == null) {
            selected.clear();
            if (checked) {
                selected.add(null);
                selected.addAll(live);
            }
        } else {
            selected.remove(null);
            if (checked) selected.add(topic);
            else selected.remove(topic);
            if (!live.isEmpty() && selected.equals(live)) selected.add(null);
        }
    }

    Set<String> query(Set<String> selected) {
        final var result = new HashSet<>(selected);
        if (result.contains("")) result.addAll(blankValues);
        return result;
    }
}
