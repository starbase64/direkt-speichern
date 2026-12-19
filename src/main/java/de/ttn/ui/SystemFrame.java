package de.ttn.ui;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.os.Build;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;

public final class SystemFrame {
    private SystemFrame() {}
    public static void install(Activity activity) {
        if (Build.VERSION.SDK_INT < 30) return;
        ViewGroup content = activity.findViewById(android.R.id.content);
        View screen = content.getChildAt(0);
        if (screen == null) return;
        content.removeView(screen);
        FrameLayout frame = new FrameLayout(activity);
        boolean night = (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        ContextThemeWrapper system = new ContextThemeWrapper(activity, android.R.style.Theme_DeviceDefault_DayNight);
        TypedValue color = new TypedValue();
        system.getTheme().resolveAttribute(android.R.attr.colorBackground, color, true);
        int background = color.resourceId == 0 ? color.data : system.getColor(color.resourceId);
        frame.setBackgroundColor(background);
        activity.getWindow().setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT < 35) {
            activity.getWindow().setStatusBarColor(background);
            activity.getWindow().setNavigationBarColor(background);
        }
        WindowInsetsController controller = activity.getWindow().getInsetsController();
        int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (controller != null) controller.setSystemBarsAppearance(night ? 0 : flags, flags);
        content.addView(frame,-1,-1);
        frame.addView(screen,-1,-1);
        frame.setOnApplyWindowInsetsListener((view,insets)->{
            int types = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
            Insets padding = insets.getInsets(types);
            view.setPadding(padding.left,padding.top,padding.right,padding.bottom);
            return new WindowInsets.Builder(insets).setInsets(types,Insets.NONE)
                .setInsetsIgnoringVisibility(types,Insets.NONE).setDisplayCutout(null).build();
        });
        frame.requestApplyInsets();
    }
}
