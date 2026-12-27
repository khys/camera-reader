package io.github.khys.camerareader;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

/** Dark two-button widget (QR / barcode) on a square charcoal
 * background; corner rounding is left to the launcher crop.
 * Buttons start scanning directly. Each placed widget can hide
 * one button via its display-item settings; the default shows
 * both. */
public class ScanWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager,
                         int[] widgetIds) {
        for (int widgetId : widgetIds) {
            updateWidget(context, manager, widgetId);
        }
    }

    @Override
    public void onDeleted(Context context, int[] widgetIds) {
        for (int widgetId : widgetIds) {
            Scan.clearWidgetItems(context, widgetId);
        }
    }

    static void updateWidget(Context context, AppWidgetManager manager,
                             int widgetId) {
        RemoteViews views = new RemoteViews(context.getPackageName(),
                R.layout.widget_scan);
        boolean showQr = Scan.widgetShowsQr(context, widgetId);
        boolean showBarcode =
                Scan.widgetShowsBarcode(context, widgetId);
        if (!showQr && !showBarcode) {
            showQr = true;
            showBarcode = true;
        }
        views.setViewVisibility(R.id.widget_qr,
                showQr ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_barcode,
                showBarcode ? View.VISIBLE : View.GONE);
        views.setOnClickPendingIntent(R.id.widget_qr,
                scanIntent(context, Scan.MODE_QR, widgetId));
        views.setOnClickPendingIntent(R.id.widget_barcode,
                scanIntent(context, Scan.MODE_BARCODE, widgetId));
        manager.updateAppWidget(widgetId, views);
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] widgetIds = manager.getAppWidgetIds(new ComponentName(
                context, ScanWidgetProvider.class));
        for (int widgetId : widgetIds) {
            updateWidget(context, manager, widgetId);
        }
    }

    private static PendingIntent scanIntent(Context context, int mode,
                                            int widgetId) {
        Intent intent = new Intent(context, ScanEntryActivity.class);
        intent.putExtra(Scan.EXTRA_MODE, mode);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context,
                widgetId * 10 + mode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }
}
