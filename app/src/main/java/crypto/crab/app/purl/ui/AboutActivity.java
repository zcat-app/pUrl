package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.utils.CustomTabsUtils.initChromeTabs;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.RequestUtils.BTC_MAXI_URL;
import static crypto.crab.app.purl.utils.RequestUtils.DEFI_URL;
import static crypto.crab.app.purl.utils.RequestUtils.SYMBOL_SWAP_URL;
import static crypto.crab.app.purl.utils.RequestUtils.TAPROT_URL;
import static crypto.crab.app.purl.utils.RequestUtils.TWITTER_URL;
import static crypto.crab.app.purl.utils.RequestUtils.WEBSITE_URL;
import static crypto.crab.app.purl.utils.RequestUtils.WITCHER_URL;
import static crypto.crab.app.purl.utils.RequestUtils.ZCAT_URL;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.Nullable;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorActivity;


public class AboutActivity extends TorActivity {

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        initChromeTabs(context);

        setContentView(R.layout.about_activity);

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });

        findViewById(R.id.twitter_button).setOnClickListener(createOnClickOpenUrl(TWITTER_URL));
        findViewById(R.id.web_button).setOnClickListener(createOnClickOpenUrl(WEBSITE_URL));
        findViewById(R.id.email_button).setOnClickListener(v->{
            final Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("plain/text");
            intent.putExtra(Intent.EXTRA_EMAIL, new String[] { "zcat-app@tuta.io"});
            intent.putExtra(Intent.EXTRA_SUBJECT, "pURL");
            intent.putExtra(Intent.EXTRA_TEXT, "");
            startActivity(Intent.createChooser(intent, ""));
        });

        findViewById(R.id.user_guide).setOnClickListener(v->{
            final var intent = new Intent(this, UserGuideActivity.class);
            startActivity(intent);
        });

        findViewById(R.id.about_defi_ad).setOnClickListener(createOnClickOpenUrl(DEFI_URL));
        findViewById(R.id.about_zcat_ad).setOnClickListener(createOnClickOpenUrl(ZCAT_URL));
        findViewById(R.id.about_witcher_ad).setOnClickListener(createOnClickOpenUrl(WITCHER_URL));
        findViewById(R.id.about_btc_maxi_ad).setOnClickListener(createOnClickOpenUrl(BTC_MAXI_URL));
        findViewById(R.id.about_taprot_ad).setOnClickListener(createOnClickOpenUrl(TAPROT_URL));
        findViewById(R.id.about_symbol_ad).setOnClickListener(createOnClickOpenUrl(SYMBOL_SWAP_URL));
    }

    private View.OnClickListener createOnClickOpenUrl(final String url) {
        return v -> visitLink(url);
    }

}
