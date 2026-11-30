package com.zui.vmguest;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class GuestActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText("VM guest launched successfully");
        text.setTextSize(24);
        setContentView(text);
    }
}
