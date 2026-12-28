package io.github.khys.camerareader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Widget trampoline: starts scanning directly in the mode the
 * tapped widget button asked for, or opens the chosen camera
 * app in photo / video mode for those buttons. */
public class ScanEntryActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getIntent().hasExtra(Scan.EXTRA_CAMERA_VIDEO)) {
            CameraLauncher.launch(this, getIntent().getBooleanExtra(
                    Scan.EXTRA_CAMERA_VIDEO, false));
            finish();
            return;
        }
        int mode = getIntent().getIntExtra(Scan.EXTRA_MODE, Scan.MODE_QR);
        ReportLog.log(this, "scan start mode=" + Scan.modeLabel(mode)
                + " from=widget");
        Intent intent = new Intent(this, ScanActivity.class);
        intent.putExtra(Scan.EXTRA_MODE, mode);
        startActivity(intent);
        finish();
    }
}
