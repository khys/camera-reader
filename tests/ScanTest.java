package io.github.khys.camerareader;

import com.google.mlkit.vision.barcode.common.Barcode;

/** JVM tests for Scan.isJanCode: only JAN/EAN/UPC numeric codes
 * qualify for the price checker handoff. */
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

        if (failures > 0) {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }
        System.out.println("ScanTest: all passed");
    }
}
