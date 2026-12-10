package androidx.core.content.pm;

import android.content.pm.PackageInfo;
import android.os.Build;

/** Minimaler Ersatz fuer androidx.core PackageInfoCompat (nur das, was androidx.webkit braucht). */
public final class PackageInfoCompat {
    private PackageInfoCompat() {}

    @SuppressWarnings("deprecation")
    public static long getLongVersionCode(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }
}
