package crypto.crab.app.purl.utils;

import android.content.Context;

/** Resolve semantic colours from the owning Activity/dialog theme, never the Application. */
public final class AppearanceResources {
    private AppearanceResources() { }
    public static int color(Context context, int attribute) {
        final var values = context.obtainStyledAttributes(new int[]{attribute});
        try { return values.getColor(0, 0); } finally { values.recycle(); }
    }
}
