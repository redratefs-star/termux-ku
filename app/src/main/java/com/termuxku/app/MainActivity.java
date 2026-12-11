package com.termuxku.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.*;

public class MainActivity extends Activity {
  TextView out; ScrollView sv; EditText in; Process p; OutputStream os;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(0xFF000000);
    sv = new ScrollView(this);
    out = new TextView(this);
    out.setTextColor(0xFF00FF66);
    out.setTypeface(Typeface.MONOSPACE);
    out.setTextSize(13);
    out.setPadding(16, 16, 16, 16);
    out.setTextIsSelectable(true);
    sv.addView(out);
    root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
    in = new EditText(this);
    in.setTextColor(0xFFFFFFFF);
    in.setHintTextColor(0xFF888888);
    in.setHint("$ ketik perintah");
    in.setTypeface(Typeface.MONOSPACE);
    in.setSingleLine(true);
    in.setImeOptions(EditorInfo.IME_ACTION_SEND);
    root.addView(in, new LinearLayout.LayoutParams(-1, -2));
    setContentView(root);
    in.setOnEditorActionListener((v, a, e) -> {
      send(in.getText().toString());
      in.setText("");
      return true;
    });
    start();
  }

  void start() {
    try {
      ProcessBuilder pb = new ProcessBuilder("/system/bin/sh");
      pb.redirectErrorStream(true);
      pb.environment().put("HOME", getFilesDir().getAbsolutePath());
      pb.environment().put("TERM", "xterm-256color");
      pb.directory(getFilesDir());
      p = pb.start();
      os = p.getOutputStream();
      new Thread(() -> {
        try (InputStream is = p.getInputStream()) {
          byte[] buf = new byte[4096];
          int n;
          while ((n = is.read(buf)) > 0) {
            final String s = new String(buf, 0, n);
            runOnUiThread(() -> append(s));
          }
        } catch (Exception e) {}
        runOnUiThread(() -> append("\n[sesi selesai]\n"));
      }).start();
    } catch (Exception e) {
      append("Error: " + e + "\n");
    }
  }

  void send(String cmd) {
    try {
      append("$ " + cmd + "\n");
      os.write((cmd + "\n").getBytes());
      os.flush();
    } catch (Exception e) {
      append("Error: " + e + "\n");
    }
  }

  void append(String s) {
    out.append(s);
    sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
  }
}
