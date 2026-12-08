package crypto.crab.app.purl.ui.web;

import android.webkit.WebView;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.util.Set;

/**
 * Browser-side containment for Tor viewers (P-028). Native TCP routing is the
 * {@link NativeFormProxyCoordinator} lease; this class removes WebRTC.
 *
 * <p>Tor cannot carry UDP, so WebRTC is removed from every page realm before page script runs.
 * The removal runs itself in each same-origin child frame created through DOM insertion,
 * {@code contentWindow}/{@code contentDocument} access or parser insertion (observed through a
 * document MutationObserver, which runs before the parser's next script). This is a page-level
 * control: it closes the measured routes, not every conceivable one.
 */
public final class TorBrowserContainment {
    static final String RTC_REMOVAL = "(function purlRtcOff(){"
            + "var SRC='('+purlRtcOff.toString()+')()';"
            + "var N=['RTCPeerConnection','webkitRTCPeerConnection','RTCDataChannel','RTCIceCandidate','RTCSessionDescription',"
            + "'RTCRtpSender','RTCRtpReceiver','RTCRtpTransceiver','RTCDtlsTransport','RTCIceTransport','RTCSctpTransport',"
            + "'RTCCertificate','RTCPeerConnectionIceEvent'];"
            + "if(window.__purlRtcOff)return;Object.defineProperty(window,'__purlRtcOff',{value:true});"
            + "N.forEach(function(n){try{Object.defineProperty(window,n,{value:undefined,writable:false,configurable:false});}catch(e){}});"
            + "function arm(w){try{if(w&&w!==window&&!w.__purlRtcOff)w.Function(SRC)();}catch(e){}}"
            + "function sweep(){try{for(var i=0;i<window.length;i++)arm(window[i]);}catch(e){}}"
            + "function after(proto,name){var d=proto&&Object.getOwnPropertyDescriptor(proto,name);if(!d)return;"
            + "if(typeof d.value==='function'){var f=d.value;Object.defineProperty(proto,name,{value:function(){var r=f.apply(this,arguments);sweep();return r;},writable:true,configurable:true});}"
            + "else if(d.set){var st=d.set;Object.defineProperty(proto,name,{get:d.get,set:function(v){st.call(this,v);sweep();},configurable:true,enumerable:d.enumerable});}}"
            + "[[Node.prototype,'appendChild'],[Node.prototype,'insertBefore'],[Node.prototype,'replaceChild'],"
            + "[Element.prototype,'append'],[Element.prototype,'prepend'],[Element.prototype,'before'],[Element.prototype,'after'],"
            + "[Element.prototype,'replaceWith'],[Element.prototype,'replaceChildren'],[Element.prototype,'insertAdjacentElement'],"
            + "[Element.prototype,'insertAdjacentHTML'],[Element.prototype,'innerHTML'],[Element.prototype,'outerHTML'],"
            + "[Element.prototype,'setHTMLUnsafe'],[DocumentFragment.prototype,'append'],[DocumentFragment.prototype,'prepend'],"
            + "[ShadowRoot.prototype,'innerHTML'],[Document.prototype,'write'],[Document.prototype,'writeln']].forEach(function(e){after(e[0],e[1]);});"
            + "[HTMLIFrameElement.prototype,HTMLFrameElement.prototype,HTMLObjectElement.prototype].forEach(function(proto){"
            + "['contentWindow','contentDocument'].forEach(function(k){var d=Object.getOwnPropertyDescriptor(proto,k);if(!d||!d.get)return;"
            + "Object.defineProperty(proto,k,{get:function(){var v=d.get.call(this);arm(v&&v.defaultView?v.defaultView:v);return v;},configurable:true,enumerable:d.enumerable});});});"
            + "try{new MutationObserver(sweep).observe(document,{childList:true,subtree:true});}catch(e){}"
            + "})();";

    /**
     * Install before the first navigation; false means the provider cannot remove WebRTC.
     * Speculative loading is left at WebView's default (disabled); pURL never enables it, and
     * its AndroidX setter is still experimental.
     */
    public static boolean install(final WebView webView) {
        if (!supportsDocumentStartScript()) return false;
        WebViewCompat.addDocumentStartJavaScript(webView, RTC_REMOVAL, Set.of("*"));
        return true;
    }

    public static boolean supportsDocumentStartScript() {
        return !documentStartUnsupportedForTests
                && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
    }

    public static boolean isDocumentStartDisabledForTests() {
        return documentStartUnsupportedForTests;
    }

    /** Instrumentation-only simulation of a provider without document-start scripts. */
    static volatile boolean documentStartUnsupportedForTests;

    private TorBrowserContainment() { }
}
