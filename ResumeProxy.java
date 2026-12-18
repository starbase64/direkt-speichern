package com.stepanic.mobilephoneproxy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

public final class ResumeProxy extends BroadcastReceiver {
    private static SharedPreferences state(Context context) {
        return context.getSharedPreferences("proxy-operation", Context.MODE_PRIVATE);
    }
    public static void started(Context context, int port) {
        if (!state(context).edit().putInt("activePort", port).commit())
            Log.w("MobilePhoneProxy", "Could not persist proxy start");
    }
    public static void stopped(Context context) {
        if (!state(context).edit().remove("activePort").commit())
            Log.w("MobilePhoneProxy", "Could not persist proxy stop");
    }
    @Override public void onReceive(Context context, Intent event) {
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(event.getAction())) return;
        int port = state(context).getInt("activePort", 0);
        if (port < 1 || port > 65535) return;
        Intent service = new Intent().setClassName(context, "com.stepanic.mobilephoneproxy.ProxyService");
        service.putExtra("port", port);
        try {
            context.startForegroundService(service);
        } catch (IllegalStateException | SecurityException e) {
            Log.w("MobilePhoneProxy", "Android declined restart after update", e);
        }
    }
}
