package io.github.khys.camerareader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Widget trampoline: starts scanning directly in the mode the
 * tapped widget button asked for. */
public class ScanEntryActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int mode = getIntent().getIntExtra(Scan.EXTRA_MODE, Scan.MODE_QR);
        ReportLog.log(this, "scan start mode=" + Scan.modeLabel(mode)
                + " from=widget");
        Intent intent = new Intent(this, ScanActivity.class);
        intent.putExtra(Scan.EXTRA_MODE, mode);
        startActivity(intent);
        finish();
    }
}
