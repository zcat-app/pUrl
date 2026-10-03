package crypto.crab.app.purl.model;

/** Storage failures are distinct from missing records and never contain saved data or file paths. */
public final class AddressBookException extends RuntimeException {
    AddressBookException() {
        super("Address book storage operation failed");
    }
}
