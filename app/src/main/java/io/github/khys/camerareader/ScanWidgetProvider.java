package io.github.khys.camerareader;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

/** Dark four-button widget (QR / barcode / photo / video) on a
 * square charcoal background; corner rounding is left to the
 * launcher crop. Scan buttons start scanning directly; the
 * photo / video buttons open the chosen camera app in that
 * mode. Each placed widget can hide buttons via its
 * display-item settings; the default shows all four. */
public class ScanWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager manager,
                         int[] widgetIds) {
        for (int widgetId : widgetIds) {
            updateWidget(context, manager, widgetId);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context,
                                          AppWidgetManager manager,
                                          int widgetId,
                                          Bundle newOptions) {
        // Resizing changes how much room each label has.
        updateWidget(context, manager, widgetId);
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
        boolean showPhoto =
                Scan.widgetShowsPhoto(context, widgetId);
        boolean showVideo =
                Scan.widgetShowsVideo(context, widgetId);
        if (!showQr && !showBarcode && !showPhoto && !showVideo) {
            showQr = true;
            showBarcode = true;
            showPhoto = true;
            showVideo = true;
        }
        views.setViewVisibility(R.id.widget_qr,
                showQr ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_barcode,
                showBarcode ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_photo,
                showPhoto ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_video,
                showVideo ? View.VISIBLE : View.GONE);
        int visible = (showQr ? 1 : 0) + (showBarcode ? 1 : 0)
                + (showPhoto ? 1 : 0) + (showVideo ? 1 : 0);
        Bundle options = manager.getAppWidgetOptions(widgetId);
        int widthDp = options == null ? 0 : options.getInt(
                AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        float fontScale = context.getResources()
                .getConfiguration().fontScale;
        float labelSp = Scan.widgetLabelTextSizeSp(
                widthDp, visible, fontScale);
        views.setTextViewTextSize(R.id.widget_qr_label,
                TypedValue.COMPLEX_UNIT_SP, labelSp);
        views.setTextViewTextSize(R.id.widget_barcode_label,
                TypedValue.COMPLEX_UNIT_SP, labelSp);
        views.setTextViewTextSize(R.id.widget_photo_label,
                TypedValue.COMPLEX_UNIT_SP, labelSp);
        views.setTextViewTextSize(R.id.widget_video_label,
                TypedValue.COMPLEX_UNIT_SP, labelSp);
        views.setOnClickPendingIntent(R.id.widget_qr,
                scanIntent(context, Scan.MODE_QR, widgetId));
        views.setOnClickPendingIntent(R.id.widget_barcode,
                scanIntent(context, Scan.MODE_BARCODE, widgetId));
        views.setOnClickPendingIntent(R.id.widget_photo,
                cameraIntent(context, widgetId, false));
        views.setOnClickPendingIntent(R.id.widget_video,
                cameraIntent(context, widgetId, true));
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

    private static PendingIntent cameraIntent(Context context,
                                              int widgetId,
                                              boolean video) {
        Intent intent = new Intent(context, ScanEntryActivity.class);
        intent.putExtra(Scan.EXTRA_CAMERA_VIDEO, video);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context,
                widgetId * 10 + (video ? 3 : 2), intent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }
}
