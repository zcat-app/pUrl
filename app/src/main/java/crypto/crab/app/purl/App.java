package crypto.crab.app.purl;

import android.app.Application;

import java.util.Locale;
import java.util.Set;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.TorUtils;
import crypto.crab.app.purl.model.AddressBookDatabase;
import io.realm.Realm;

public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        final var context = getApplicationContext();

        Realm.init(getApplicationContext());
        Realm.setDefaultConfiguration(AddressBookDatabase.configuration());

        final var defaultLanguage = Locale.getDefault().getLanguage();
        final var savedLanguage = SharedPreferencesUtils.getAppLanguage(context);

        if (savedLanguage == null) {
            if (Set.of("cs", "en", "es", "ru").contains(defaultLanguage)) {
                SharedPreferencesUtils.setAppLanguage(context, defaultLanguage);
            }
            else {
                SharedPreferencesUtils.setAppLanguage(context, "en");
            }
        }

        TorUtils.createHttpClientsInThread(SharedPreferencesUtils.isAppUseTor(context));

    }
}
