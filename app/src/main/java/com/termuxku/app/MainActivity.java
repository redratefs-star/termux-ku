package com.termuxku.app;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import com.termux.terminal.*;
import com.termux.view.*;
import java.io.*;

public class MainActivity extends Activity implements TerminalSessionClient, TerminalViewClient {
  TerminalView tv;
  TerminalSession ses;
  TextView info;
  Button ctrlBtn;
  boolean ctrl = false;
  File home, root;

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    home = getFilesDir();
    root = new File(home, "rootfs");

    LinearLayout col = new LinearLayout(this);
    col.setOrientation(LinearLayout.VERTICAL);
    col.setBackgroundColor(0xFF000000);

    info = new TextView(this);
    info.setTextColor(0xFFFFFF00);
    info.setPadding(16, 16, 16, 16);
    info.setText("Menyiapkan Linux (pertama kali sekitar 1 menit)...");
    col.addView(info);

    tv = new TerminalView(this, null);
    tv.setTerminalViewClient(this);
    tv.setTextSize(30);
    col.addView(tv, new LinearLayout.LayoutParams(-1, 0, 1f));

    HorizontalScrollView hs = new HorizontalScrollView(this);
    LinearLayout row = new LinearLayout(this);
    hs.addView(row);
    row.addView(key("ESC", "\u001b"));
    row.addView(key("TAB", "\t"));
    ctrlBtn = new Button(this);
    ctrlBtn.setText("CTRL");
    ctrlBtn.setOnClickListener(v -> { ctrl = !ctrl; ctrlBtn.setAlpha(ctrl ? 0.4f : 1f); });
    row.addView(ctrlBtn);
    row.addView(key("↑", "\u001b[A"));
    row.addView(key("↓", "\u001b[B"));
    row.addView(key("←", "\u001b[D"));
    row.addView(key("→", "\u001b[C"));
    row.addView(key("-", "-"));
    row.addView(key("/", "/"));
    row.addView(key("|", "|"));
    row.addView(key("~", "~"));
    col.addView(hs);
    setContentView(col);

    new Thread(() -> {
      String err = null;
      try { prepare(); } catch (Exception e) { err = e.toString(); }
      final String er = err;
      runOnUiThread(() -> {
        if (er != null) { info.setText("Gagal: " + er); return; }
        info.setVisibility(View.GONE);
        startSession();
      });
    }).start();
  }

  void send(String s) {
    if (ses == null) return;
    byte[] b = s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    ses.write(b, 0, b.length);
  }

  Button key(String label, String seq) {
    Button bt = new Button(this);
    bt.setText(label);
    bt.setOnClickListener(v -> { send(seq); });
    return bt;
  }

  void copy(InputStream in, File out) throws IOException {
    out.getParentFile().mkdirs();
    try (OutputStream o = new FileOutputStream(out)) {
      byte[] buf = new byte[65536];
      int n;
      while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
    }
    in.close();
  }

  void prepare() throws Exception {
    String nl = getApplicationInfo().nativeLibraryDir;
    copy(new FileInputStream(new File(nl, "libtalloc.so")), new File(home, "lib/libtalloc.so.2"));
    new File(home, "tmp").mkdirs();
    File done = new File(root, ".done");
    if (!done.exists()) {
      root.mkdirs();
      File tgz = new File(home, "rootfs.tar.gz");
      copy(getAssets().open("rootfs.tar.gz"), tgz);
      Process p = new ProcessBuilder("/system/bin/tar", "-xzf", tgz.getPath(), "-C", root.getPath())
          .redirectErrorStream(true).start();
      StringBuilder sb = new StringBuilder();
      try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
        String l;
        while ((l = r.readLine()) != null) sb.append(l).append('\n');
      }
      if (p.waitFor() != 0) throw new IOException("tar gagal: " + sb);
      tgz.delete();
      done.createNewFile();
    }
    try (FileWriter w = new FileWriter(new File(root, "etc/resolv.conf"))) {
      w.write("nameserver 8.8.8.8\nnameserver 1.1.1.1\n");
    }
  }

  void startSession() {
    String nl = getApplicationInfo().nativeLibraryDir;
    String[] args = {
      "proot", "--link2symlink", "-0", "-r", root.getPath(),
      "-b", "/dev", "-b", "/proc", "-b", "/sys",
      "-w", "/root",
      "/usr/bin/env", "-i",
      "HOME=/root",
      "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
      "TERM=xterm-256color", "LANG=C.UTF-8",
      "/bin/sh", "-l"
    };
    String[] env = {
      "PROOT_LOADER=" + nl + "/libproot-loader.so",
      "PROOT_TMP_DIR=" + home.getPath() + "/tmp",
      "LD_LIBRARY_PATH=" + home.getPath() + "/lib",
      "PROOT_NO_SECCOMP=1",
      "TERM=xterm-256color"
    };
    ses = new TerminalSession(nl + "/libproot.so", home.getPath(), args, env, 2000, this);
    tv.attachSession(ses);
    tv.requestFocus();
    ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(tv, 0);
  }

  // ---- TerminalSessionClient ----
  public void onTextChanged(TerminalSession s) { tv.onScreenUpdated(); }
  public void onTitleChanged(TerminalSession s) {}
  public void onSessionFinished(TerminalSession s) { finish(); }
  public void onCopyTextToClipboard(TerminalSession s, String t) {
    ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("t", t));
  }
  public void onPasteTextFromClipboard(TerminalSession s) {
    ClipData d = ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip();
    if (d != null && d.getItemCount() > 0 && d.getItemAt(0).getText() != null)
      send(d.getItemAt(0).getText().toString());
  }
  public void onBell(TerminalSession s) {}
  public void onColorsChanged(TerminalSession s) {}
  public void onTerminalCursorStateChange(boolean state) {}
  public void setTerminalShellPid(TerminalSession s, int pid) {}
  public Integer getTerminalCursorStyle() { return 0; }

  // ---- TerminalViewClient ----
  public float onScale(float scale) { return 1.0f; }
  public void onSingleTapUp(MotionEvent e) {
    ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(tv, 0);
  }
  public boolean shouldBackButtonBeMappedToEscape() { return false; }
  public boolean shouldEnforceCharBasedInput() { return false; }
  public boolean shouldUseCtrlSpaceWorkaround() { return false; }
  public boolean isTerminalViewSelected() { return true; }
  public void copyModeChanged(boolean copyMode) {}
  public boolean onKeyDown(int keyCode, KeyEvent e, TerminalSession s) { return false; }
  public boolean onKeyUp(int keyCode, KeyEvent e) { return false; }
  public boolean onLongPress(MotionEvent e) { return false; }
  public boolean readControlKey() {
    boolean c = ctrl;
    if (c) { ctrl = false; runOnUiThread(() -> ctrlBtn.setAlpha(1f)); }
    return c;
  }
  public boolean readAltKey() { return false; }
  public boolean readShiftKey() { return false; }
  public boolean readFnKey() { return false; }
  public boolean onCodePoint(int cp, boolean ctrlDown, TerminalSession s) { return false; }
  public void onEmulatorSet() {}

  // ---- log ----
  public void logError(String t, String m) {}
  public void logWarn(String t, String m) {}
  public void logInfo(String t, String m) {}
  public void logDebug(String t, String m) {}
  public void logVerbose(String t, String m) {}
  public void logStackTraceWithMessage(String t, String m, Exception e) {}
  public void logStackTrace(String t, Exception e) {}
}
