package com.zui.vmguest;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class GuestActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        traceWindowSession();
        TextView text = new TextView(this);
        text.setText(R.string.guest_message);
        text.setTextSize(24);
        setContentView(text);
    }

    // Fixture-only diagnostics: capture the exception/result that Android's
    // failed-window cleanup can otherwise mask with a secondary NPE.
    private void traceWindowSession() {
        try {
            Class<?> global = Class.forName("android.view.WindowManagerGlobal");
            java.lang.reflect.Method get = global.getDeclaredMethod("getWindowSession");
            get.setAccessible(true);
            Object original = get.invoke(null);
            java.lang.reflect.Field field = global.getDeclaredField("sWindowSession");
            field.setAccessible(true);
            Class<?> session = Class.forName("android.view.IWindowSession");
            Object tracing = java.lang.reflect.Proxy.newProxyInstance(session.getClassLoader(),
                new Class<?>[]{session}, (proxy, method, args) -> {
                    try {
                        Object result = method.invoke(original, args);
                        if (method.getName().startsWith("addToDisplay"))
                            android.util.Log.e("VmWindowTrace", method.getName() + " result=" + result);
                        return result;
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        android.util.Log.e("VmWindowTrace", method.getName() + " failed", e.getCause());
                        throw e.getCause();
                    }
                });
            field.set(null, tracing);
        } catch (Throwable e) {
            android.util.Log.e("VmWindowTrace", "Could not install fixture tracing", e);
        }
    }
}
