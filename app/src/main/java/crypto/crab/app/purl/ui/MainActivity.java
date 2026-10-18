package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.web.PrivateLibraryActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/**
 * Home screen activity with the main menu.
 */
public class MainActivity extends AppCompatActivity {

    private String originalLanguage;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

        setContentView(R.layout.main_activity);

        findViewById(R.id.manual).setOnClickListener(v->{
            final var intent = new Intent(this, PurlActivity.class);
            startActivity(intent);
        });

        findViewById(R.id.address).setOnClickListener(v->{
            final var intent = new Intent(this, AddressBookActivity.class);
            startActivity(intent);
        });

        findViewById(R.id.archive).setOnClickListener(v->{
            final var intent = new Intent(this, WebActivity.class);
            startActivity(intent);
        });
        findViewById(R.id.live_receive).setOnClickListener(v->startActivity(new Intent(this,PrivateLibraryActivity.class).putExtra(PrivateLibraryActivity.RECEIVE_LIVE,true)));
        findViewById(R.id.private_library).setOnClickListener(v->startActivity(new Intent(this,PrivateLibraryActivity.class)));

        findViewById(R.id.settings).setOnClickListener(v->{
            final var intent = new Intent(this, SettingsActivity.class);
            startActivity(intent);
        });

        findViewById(R.id.about).setOnClickListener(v->{
            final var intent = new Intent(this, AboutActivity.class);
            startActivity(intent);
        });

        findViewById(R.id.exit).setOnClickListener(v->{
            finish();
        });

        originalLanguage = SharedPreferencesUtils.getAppLanguage(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!originalLanguage.equals(SharedPreferencesUtils.getAppLanguage(this))) {
            recreate();
        }
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }
}
