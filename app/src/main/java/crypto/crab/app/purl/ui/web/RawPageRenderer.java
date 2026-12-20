package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

/** B-4 local renderer. It receives neither an archive path nor a storage descriptor.
 * Its source reservation remains held until destroy and original stream closure. */
final class RawPageRenderer {
    final WebView view;
    private final RawSavedPage page;
    private final long generation;
    private volatile boolean destroyed,failed,limited;
    private final Consumer<Boolean> ready;
    @SuppressWarnings("deprecation")
    RawPageRenderer(Context context,RawSavedPage page,Consumer<Boolean> ready) throws IOException {
        if (ViewerProviderStartup.PROCESS.state() == ViewerProviderStartup.State.FAILED)
            throw new IOException("WebView provider startup failed");
        this.page=page;this.ready=ready;generation=page.beginRenderer();
        WebView created=null;
        try {
            created=new WebView(context);view=created;view.setSaveEnabled(false);
            view.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            final var settings=view.getSettings();settings.setJavaScriptEnabled(false);
            settings.setDomStorageEnabled(false);settings.setDatabaseEnabled(false);settings.setGeolocationEnabled(false);
            settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
            settings.setAllowFileAccessFromFileURLs(false);settings.setAllowUniversalAccessFromFileURLs(false);
            settings.setBlockNetworkLoads(true);settings.setLoadsImagesAutomatically(true);settings.setBlockNetworkImage(false);
            settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
            settings.setSafeBrowsingEnabled(crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseSafeBrowsing(context));
            // Saved HTTP identifiers are local resources, including in an HTTPS-root archive.
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
            settings.setSupportMultipleWindows(false);settings.setJavaScriptCanOpenWindowsAutomatically(false);
            view.setDownloadListener((url,agent,disposition,mime,length)->{});
            view.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){return true;}
                @Override public boolean shouldOverrideUrlLoading(WebView v,String url){return true;}
                @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest request) {
                    return resource(request.isForMainFrame(),request.getMethod(),request.getUrl().toString());
                }
                @Override public void onPageFinished(WebView v,String url){
                    if(!destroyed && !failed && page.current(generation) && page.base.equals(url))ready.accept(true);
                }
                @Override public void onReceivedError(WebView v,WebResourceRequest request,android.webkit.WebResourceError error){
                    if(!destroyed && request.isForMainFrame()){page.rendererFailed(generation);failed=true;ready.accept(false);}
                }
                @Override public boolean onRenderProcessGone(WebView v,android.webkit.RenderProcessGoneDetail detail){
                    if(!destroyed){page.rendererFailed(generation);failed=true;ready.accept(false);}return true;
                }
            });
            page.watch(generation,()->{failed=true;view.post(()->{if(!destroyed)ready.accept(false);});});
            view.loadUrl(page.base); // Exact root bytes are supplied by the one-use local intercept.
        } catch(IOException|RuntimeException|Error failure) {
            page.revoke(generation);if(created!=null)created.destroy();page.rendererDestroyed(generation);throw failure;
        }
    }
    private WebResourceResponse resource(boolean main,String method,String url) {
        try {
            final var saved=main?page.main(generation,method,url):page.open(generation,method,url);
            if(saved!=null)return new WebResourceResponse(saved.mime,saved.charset,200,"OK",Map.of("Cache-Control","no-store"),saved);
        } catch(RawSavedPage.Limit limit){page.rendererFailed(generation);limited=true;failed=true;view.post(()->{if(!destroyed)ready.accept(false);});}
        catch(IOException|RuntimeException ignored){/* Retired/missing never delegates to the network or provider. */}
        if(main)view.post(()->{if(!destroyed){failed=true;ready.accept(false);}});
        return new WebResourceResponse("text/plain","UTF-8",403,"Local resource unavailable",Map.of("Cache-Control","no-store"),new ByteArrayInputStream(new byte[0]));
    }
    boolean limited(){return limited;}
    boolean failed(){return failed;}
    boolean owns(RawSavedPage candidate){return page==candidate && !destroyed;}
    void destroy() throws IOException {
        if(destroyed)return;page.revoke(generation);ready.accept(false);view.getSettings().setBlockNetworkLoads(true);
        view.stopLoading();view.setDownloadListener(null);
        final var parent=view.getParent();if(parent instanceof android.view.ViewGroup group)group.removeView(view);
        view.destroy();page.rendererDestroyed(generation);destroyed=true;
    }
}
