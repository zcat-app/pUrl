package crypto.crab.app.purl.model;

import java.io.File;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

/** Path admission, not an assertion that a system backup transport ran. */
public class PrivateContentBackupAgentTest {
    @Rule public final TemporaryFolder temporary=new TemporaryFolder();
    @Test public void profileAndNoBackupPathsAreRefusedWhileBookmarkAndSettingsPathsRemainEligible() throws Exception {
        final var root=temporary.newFolder("data");final var noBackup=new File(root,"no_backup");
        for(final var path:new String[]{"no_backup/owned-content/journal","app_webview/Default/Cache/payload","app_webview/Default/Cookies","app_webview_another/Default/History","shared_prefs/WebViewChromiumPrefs.xml","shared_prefs/WebViewChromiumPrefs.xml.bak"})assertTrue(path,PrivateContentBackupAgent.privatePath(root,noBackup,new File(root,path)));
        for(final var path:new String[]{"files/address-book.realm","shared_prefs/APP_SETTINGS.xml","files/SavedWebArchives/user.mht","app_webviewer/ordinary"})assertFalse(path,PrivateContentBackupAgent.privatePath(root,noBackup,new File(root,path)));
        assertFalse(PrivateContentBackupAgent.privatePath(root,noBackup,new File(temporary.getRoot(),"unrelated/app_webview/file")));
    }
    @Test public void canonicalAliasesCannotBypassPrivateRestoreAdmission() throws Exception {
        final var root=temporary.newFolder("data");final var noBackup=new File(root,"no_backup");assertTrue(noBackup.mkdir());
        Files.createSymbolicLink(new File(root,"alias").toPath(),noBackup.toPath());
        assertTrue(PrivateContentBackupAgent.privatePath(root,noBackup,new File(root,"alias/private")));
        assertTrue(PrivateContentBackupAgent.privatePath(root,noBackup,new File(root,"files/../app_webview/Cache/old")));
    }
}
