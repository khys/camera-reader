package io.github.khys.camerareader;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.MediaStore;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Launches the user's chosen ordinary camera app.
 *
 * The choice is stored as a package name, the sentinel
 * {@link #STANDARD} for the device default camera, or nothing at
 * all before the user picks: unset means Open Camera when it is
 * installed, otherwise the standard camera. If a chosen app has
 * been uninstalled since, launching falls back to the standard
 * camera and says so, instead of doing nothing. */
final class CameraLauncher {
    static final String OPEN_CAMERA_PACKAGE =
            "net.sourceforge.opencamera";
    /** Stored value meaning "the standard camera, explicitly". */
    static final String STANDARD = "standard";
    private static final String PREFS = "scan";
    private static final String KEY_TARGET = "camera_target";

    private CameraLauncher() {
    }

    /** One selectable camera app. */
    static final class Candidate {
        final String packageName;
        final String label;

        Candidate(String packageName, String label) {
            this.packageName = packageName;
            this.label = label;
        }
    }

    // ---------- pure decision logic (unit tested) ----------

    /** Package to launch, or null for the standard camera. */
    static String effectivePackage(String stored,
                                   boolean openCameraInstalled,
                                   boolean storedInstalled) {
        if (stored == null) {
            return openCameraInstalled ? OPEN_CAMERA_PACKAGE : null;
        }
        if (STANDARD.equals(stored)) {
            return null;
        }
        return storedInstalled ? stored : null;
    }

    /** True when a chosen app is gone and the standard camera
     * will be opened instead. */
    static boolean isFallback(String stored,
                              boolean storedInstalled) {
        return stored != null && !STANDARD.equals(stored)
                && !storedInstalled;
    }

    // ---------- stored choice ----------

    static String storedTarget(Context context) {
        return prefs(context).getString(KEY_TARGET, null);
    }

    static void setTarget(Context context, String target) {
        prefs(context).edit().putString(KEY_TARGET, target).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- discovery ----------

    /** Installed apps that can act as a camera, Open Camera
     * first, then by label. This app itself is excluded: its
     * scanning screen is not an ordinary camera. */
    static List<Candidate> candidates(Context context) {
        PackageManager pm = context.getPackageManager();
        Map<String, String> byPackage = new LinkedHashMap<>();
        String[] actions = {
                MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA,
                MediaStore.ACTION_IMAGE_CAPTURE,
                MediaStore.INTENT_ACTION_VIDEO_CAMERA,
                MediaStore.ACTION_VIDEO_CAPTURE,
        };
        for (String action : actions) {
            List<ResolveInfo> resolved;
            try {
                resolved = pm.queryIntentActivities(
                        new Intent(action), 0);
            } catch (RuntimeException e) {
                continue;
            }
            for (ResolveInfo info : resolved) {
                String pkg = info.activityInfo.packageName;
                if (pkg.equals(context.getPackageName())
                        || byPackage.containsKey(pkg)) {
                    continue;
                }
                CharSequence label = info.loadLabel(pm);
                byPackage.put(pkg,
                        label == null ? pkg : label.toString());
            }
        }
        // Open Camera may not advertise either intent on every
        // device; include it by package when present.
        if (!byPackage.containsKey(OPEN_CAMERA_PACKAGE)
                && isInstalled(context, OPEN_CAMERA_PACKAGE)) {
            byPackage.put(OPEN_CAMERA_PACKAGE,
                    labelOf(context, OPEN_CAMERA_PACKAGE));
        }
        List<Candidate> list = new ArrayList<>();
        for (Map.Entry<String, String> entry : byPackage.entrySet()) {
            list.add(new Candidate(entry.getKey(), entry.getValue()));
        }
        Collections.sort(list, (a, b) -> {
            boolean aOpen = OPEN_CAMERA_PACKAGE.equals(a.packageName);
            boolean bOpen = OPEN_CAMERA_PACKAGE.equals(b.packageName);
            if (aOpen != bOpen) {
                return aOpen ? -1 : 1;
            }
            return a.label.compareTo(b.label);
        });
        return list;
    }

    static boolean isInstalled(Context context, String packageName) {
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static String labelOf(Context context, String packageName) {
        try {
            PackageManager pm = context.getPackageManager();
            CharSequence label = pm.getApplicationLabel(
                    pm.getApplicationInfo(packageName, 0));
            return label == null ? packageName : label.toString();
        } catch (PackageManager.NameNotFoundException e) {
            return packageName;
        }
    }

    /** Human-readable current target for the settings row,
     * including the fallback state when the chosen app is gone. */
    static String statusLabel(Context context) {
        String stored = storedTarget(context);
        boolean openInstalled =
                isInstalled(context, OPEN_CAMERA_PACKAGE);
        boolean storedInstalled = stored != null
                && !STANDARD.equals(stored)
                && isInstalled(context, stored);
        if (isFallback(stored, storedInstalled)) {
            return "起動先: 選択したカメラアプリが見つからないため、"
                    + "標準カメラを開きます";
        }
        String pkg = effectivePackage(stored, openInstalled,
                storedInstalled);
        if (pkg == null) {
            return "起動先: 標準カメラ";
        }
        return "起動先: " + labelOf(context, pkg);
    }

    // ---------- launch ----------

    /** Opens the chosen camera app in photo or video mode;
     * falls back to the standard camera (with a visible notice)
     * when the chosen app is gone or cannot be started. The
     * package is named explicitly and the mode intent sent to
     * it, so e.g. Open Camera opens in the asked mode (its
     * history documents INTENT_ACTION_VIDEO_CAMERA /
     * ACTION_VIDEO_CAPTURE support and switching to photo mode
     * for the still-image intents). */
    static void launch(Activity activity, boolean video) {
        String stored = storedTarget(activity);
        boolean openInstalled =
                isInstalled(activity, OPEN_CAMERA_PACKAGE);
        boolean storedInstalled = stored != null
                && !STANDARD.equals(stored)
                && isInstalled(activity, stored);
        if (isFallback(stored, storedInstalled)) {
            Toast.makeText(activity,
                    "選択したカメラアプリが見つからないため、"
                            + "標準カメラを開きます",
                    Toast.LENGTH_LONG).show();
        }
        String pkg = effectivePackage(stored, openInstalled,
                storedInstalled);
        ReportLog.log(activity, "camera launch target="
                + (pkg == null ? "standard" : pkg)
                + " mode=" + (video ? "video" : "photo"));
        if (pkg != null && launchPackage(activity, pkg, video)) {
            return;
        }
        if (pkg != null) {
            Toast.makeText(activity,
                    "選択したカメラアプリを開けなかったため、"
                            + "標準カメラを開きます",
                    Toast.LENGTH_LONG).show();
        }
        if (!launchStandard(activity, video)) {
            Toast.makeText(activity,
                    "カメラアプリが見つかりません",
                    Toast.LENGTH_LONG).show();
        }
    }

    /** Mode intents in preference order. The still/video camera
     * intents open the camera app in that mode; the capture
     * intents are the fallback for apps that only handle those. */
    static String[] actionsForMode(boolean video) {
        if (video) {
            return new String[]{
                    MediaStore.INTENT_ACTION_VIDEO_CAMERA,
                    MediaStore.ACTION_VIDEO_CAPTURE,
            };
        }
        return new String[]{
                MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA,
                MediaStore.ACTION_IMAGE_CAPTURE,
        };
    }

    private static boolean launchPackage(Activity activity,
                                         String packageName,
                                         boolean video) {
        for (String action : actionsForMode(video)) {
            Intent intent = new Intent(action);
            intent.setPackage(packageName);
            if (tryStart(activity, intent)) {
                return true;
            }
        }
        // Last resort: plain launch (mode is then whatever the
        // app last used).
        Intent launch = activity.getPackageManager()
                .getLaunchIntentForPackage(packageName);
        return launch != null && tryStart(activity, launch);
    }

    private static boolean launchStandard(Activity activity,
                                          boolean video) {
        for (String action : actionsForMode(video)) {
            if (tryStart(activity, new Intent(action))) {
                return true;
            }
        }
        return false;
    }

    private static boolean tryStart(Activity activity, Intent intent) {
        try {
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
}
