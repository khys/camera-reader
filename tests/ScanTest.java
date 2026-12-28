package io.github.khys.camerareader;

import com.google.mlkit.vision.barcode.common.Barcode;

/** JVM tests for Scan.isJanCode (only JAN/EAN/UPC numeric codes
 * qualify for the price checker handoff) and the widget label
 * text size calculation. */
public final class ScanTest {
    private static int failures;

    private static void check(String name, boolean actual,
                              boolean expected) {
        if (actual != expected) {
            failures++;
            System.out.println("FAIL " + name + ": expected <"
                    + expected + "> but was <" + actual + ">");
        }
    }

    private static void checkSp(String name, float actual,
                                float expected) {
        if (Math.abs(actual - expected) > 0.001f) {
            failures++;
            System.out.println("FAIL " + name + ": expected <"
                    + expected + "> but was <" + actual + ">");
        }
    }

    public static void main(String[] args) {
        check("EAN-13 digits",
                Scan.isJanCode(Barcode.FORMAT_EAN_13, "4901234567894"),
                true);
        check("EAN-8 digits",
                Scan.isJanCode(Barcode.FORMAT_EAN_8, "49012345"), true);
        check("UPC-A digits",
                Scan.isJanCode(Barcode.FORMAT_UPC_A, "012345678905"),
                true);
        check("UPC-E digits",
                Scan.isJanCode(Barcode.FORMAT_UPC_E, "01234565"), true);
        check("Code 128 digits excluded",
                Scan.isJanCode(Barcode.FORMAT_CODE_128, "4901234567894"),
                false);
        check("Code 39 excluded",
                Scan.isJanCode(Barcode.FORMAT_CODE_39, "12345"), false);
        check("ITF excluded",
                Scan.isJanCode(Barcode.FORMAT_ITF, "12345678901234"),
                false);
        check("QR excluded",
                Scan.isJanCode(Barcode.FORMAT_QR_CODE, "4901234567894"),
                false);
        check("non-digit value",
                Scan.isJanCode(Barcode.FORMAT_EAN_13, "49012345678A"),
                false);
        check("empty value",
                Scan.isJanCode(Barcode.FORMAT_EAN_13, ""), false);
        check("null value",
                Scan.isJanCode(Barcode.FORMAT_EAN_13, null), false);
        check("unknown format", Scan.isJanCode(0, "4901234567894"),
                false);

        // Widget labels: narrow two-column placement, four tiles.
        checkSp("160dp 4 tiles font 1.0",
                Scan.widgetLabelTextSizeSp(160, 4, 1.0f), 11.5f);
        checkSp("160dp 4 tiles font 1.3",
                Scan.widgetLabelTextSizeSp(160, 4, 1.3f), 8.5f);
        checkSp("180dp 4 tiles font 1.3",
                Scan.widgetLabelTextSizeSp(180, 4, 1.3f), 10f);
        checkSp("wide widget capped at 12sp",
                Scan.widgetLabelTextSizeSp(320, 4, 1.3f), 12f);
        checkSp("minimum resize width floored at 8sp",
                Scan.widgetLabelTextSizeSp(110, 4, 1.3f), 8f);
        checkSp("unknown width assumes narrow",
                Scan.widgetLabelTextSizeSp(0, 4, 1.0f), 11.5f);
        checkSp("two visible tiles get full size",
                Scan.widgetLabelTextSizeSp(160, 2, 1.3f), 12f);

        if (failures > 0) {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }
        System.out.println("ScanTest: all passed");
    }
}
