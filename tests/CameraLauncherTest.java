package io.github.khys.camerareader;

import android.provider.MediaStore;

/** JVM tests for CameraLauncher's pure decision logic: default
 * target, explicit choice, standard choice, and the fallback
 * when a chosen app has been uninstalled. */
public final class CameraLauncherTest {
    private static int failures;

    private static void check(String name, Object actual,
                              Object expected) {
        if (expected == null ? actual != null
                : !expected.equals(actual)) {
            failures++;
            System.out.println("FAIL " + name + ": expected <"
                    + expected + "> but was <" + actual + ">");
        }
    }

    public static void main(String[] args) {
        String open = CameraLauncher.OPEN_CAMERA_PACKAGE;
        String other = "com.example.camera";

        // Unset: Open Camera when present, else standard.
        check("unset + open camera",
                CameraLauncher.effectivePackage(null, true, false),
                open);
        check("unset + no open camera",
                CameraLauncher.effectivePackage(null, false, false),
                null);
        check("unset is not fallback",
                CameraLauncher.isFallback(null, false), false);

        // Explicit standard always wins.
        check("standard chosen",
                CameraLauncher.effectivePackage(
                        CameraLauncher.STANDARD, true, false),
                null);
        check("standard is not fallback",
                CameraLauncher.isFallback(
                        CameraLauncher.STANDARD, false), false);

        // Explicit app, still installed.
        check("chosen app installed",
                CameraLauncher.effectivePackage(other, true, true),
                other);
        check("chosen app installed is not fallback",
                CameraLauncher.isFallback(other, true), false);

        // Explicit app, uninstalled since: standard + fallback.
        check("chosen app gone",
                CameraLauncher.effectivePackage(other, true, false),
                null);
        check("chosen app gone is fallback",
                CameraLauncher.isFallback(other, false), true);

        // Mode intents: video first for video, still first for
        // photo, capture intents as fallback.
        check("photo actions",
                String.join(",", CameraLauncher.actionsForMode(false)),
                MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA + ","
                        + MediaStore.ACTION_IMAGE_CAPTURE);
        check("video actions",
                String.join(",", CameraLauncher.actionsForMode(true)),
                MediaStore.INTENT_ACTION_VIDEO_CAMERA + ","
                        + MediaStore.ACTION_VIDEO_CAPTURE);

        if (failures > 0) {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }
        System.out.println("CameraLauncherTest: all passed");
    }
}
