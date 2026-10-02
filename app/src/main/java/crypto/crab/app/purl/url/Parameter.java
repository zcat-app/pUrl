package crypto.crab.app.purl.url;

import java.util.Objects;

/**
 * Data holder for URL params
 */
public class Parameter {
    public final String key;
    public final String value;
    public final boolean inFragment;
    public boolean shouldBeAdded; //true if should be kept for HTTP request

    public Parameter(String key, String value) {
        this(key, value, false);
    }

    public Parameter(String key, String value, boolean inFragment) {
        this.inFragment = inFragment;
        this.key = key;
        this.value = value;
        this.shouldBeAdded = false;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;
        Parameter parameter = (Parameter) o;
        return inFragment == parameter.inFragment
                && Objects.equals(key, parameter.key)
                && Objects.equals(value, parameter.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(key, value, inFragment);
    }
}
