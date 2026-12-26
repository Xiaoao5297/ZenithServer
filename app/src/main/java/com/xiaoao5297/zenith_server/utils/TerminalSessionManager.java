package com.xiaoao5297.zenith_server.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.inputmethod.InputMethodManager;

import com.termux.terminal.TerminalEmulator;
import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.termux.view.TerminalView;
import com.termux.view.TerminalViewClient;
import com.xiaoao5297.zenith_server.activity.MainActivity;

import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;

/** Application-lifetime owner of the server PTY and its Termux terminal emulator. */
public final class TerminalSessionManager implements TerminalSessionClient, TerminalViewClient {
    private static final String TAG = "ZenithTerminal";
    private static final int TRANSCRIPT_ROWS = 10000;

    private static TerminalSessionManager instance;

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TerminalSession session;
    private TerminalView terminalView;
    private long startTime;
    private final List<String> pendingLocalLines = new ArrayList<>();

    private TerminalSessionManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public static synchronized void init(Context context) {
        if (instance == null) instance = new TerminalSessionManager(context);
    }

    private static TerminalSessionManager get() {
        if (instance == null) throw new IllegalStateException("TerminalSessionManager is not initialized");
        return instance;
    }

    public static void start(String executable, String cwd, String[] args, String[] environment) {
        get().startOnMain(executable, cwd, args, environment);
    }

    private void startOnMain(final String executable, final String cwd, final String[] args, final String[] environment) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post(() -> startOnMain(executable, cwd, args, environment));
            return;
        }
        if (isRunning()) return;
        try {
            startTime = System.currentTimeMillis();
            session = new TerminalSession(executable, cwd, args, environment, TRANSCRIPT_ROWS, this);
            if (terminalView != null) terminalView.attachSession(session);
            else session.updateSize(80, 24, 10, 20);
            for (String line : pendingLocalLines) appendLocalLine(line);
            pendingLocalLines.clear();
            notifyStateChanged();
        } catch (Exception e) {
            session = null;
            logLine("[ZenithServer] Unable to create terminal session: " + e);
            MainActivity.postStartFailedWarning();
            MainActivity.postStopService();
            notifyStateChanged();
        }
    }

    public static void attach(TerminalView view) {
        get().attachOnMain(view);
    }

    private void attachOnMain(TerminalView view) {
        terminalView = view;
        view.setTerminalViewClient(this);
        applyPreferences();
        if (session != null) view.attachSession(session);
    }

    public static void detach(TerminalView view) {
        if (instance != null && instance.terminalView == view) instance.terminalView = null;
    }

    public static boolean isRunning() {
        return instance != null && instance.session != null && instance.session.isRunning();
    }

    public static void write(String command) {
        if (instance == null || instance.session == null) return;
        instance.session.write(command + "\r");
    }

    public static void stop() {
        if (instance == null || instance.session == null) return;
        instance.session.finishIfRunning();
    }

    public static void clear() {
        if (instance == null || instance.session == null || instance.session.getEmulator() == null) return;
        TerminalSession session = instance.session;
        TerminalEmulator emulator = session.getEmulator();
        emulator.getScreen().clearTranscript();
        byte[] clearScreen = "\u001b[2J\u001b[H".getBytes(StandardCharsets.UTF_8);
        emulator.append(clearScreen, clearScreen.length);
        if (instance.terminalView != null) {
            instance.terminalView.setTopRow(0);
        }
        instance.onTextChanged(session);
    }

    public static String getTranscriptText() {
        if (instance == null || instance.session == null || instance.session.getEmulator() == null) return "";
        TerminalEmulator emulator = instance.session.getEmulator();
        return emulator.getScreen().getSelectedText(0, -emulator.getScreen().getActiveTranscriptRows(),
            emulator.mColumns, emulator.mRows - 1);
    }

    public static void logLine(final String line) {
        if (instance == null) return;
        instance.mainHandler.post(() -> instance.appendLocalLine(line));
    }

    private void appendLocalLine(String line) {
        if (session == null || session.getEmulator() == null) {
            pendingLocalLines.add(line);
            return;
        }
        byte[] data = (line + "\r\n").getBytes(StandardCharsets.UTF_8);
        session.getEmulator().append(data, data.length);
        onTextChanged(session);
    }

    public static void applyPreferences() {
        if (instance == null || instance.terminalView == null) return;
        int size = ConfigProvider.getInt("ConsoleFontSize", 16);
        instance.terminalView.setTextSize(size);
        String font = ConfigProvider.getString("ConsoleFont", "default");
        Typeface typeface = Typeface.DEFAULT;
        if (!"default".equals(font)) {
            try { typeface = Typeface.createFromAsset(instance.context.getAssets(), "fonts/" + font); }
            catch (Exception e) { Log.w(TAG, "Unable to load terminal font", e); }
        }
        instance.terminalView.setTypeface(typeface);
    }

    private void notifyStateChanged() {
        MainActivity.postMessage(MainActivity.ACTION_SERVER_STATE_CHANGED, 0, null);
    }

    @Override public void onTextChanged(TerminalSession changedSession) {
        if (terminalView != null) terminalView.onScreenUpdated();
    }
    @Override public void onTitleChanged(TerminalSession changedSession) { }
    @Override public void onSessionFinished(TerminalSession finishedSession) {
        if (session != finishedSession) return;
        boolean longEnough = System.currentTimeMillis() - startTime >= 3000;
        if (longEnough) logLine("[ZenithServer] Server was stopped.");
        else {
            logLine("[ZenithServer] Server start failed!");
            MainActivity.postStartFailedWarning();
        }
        boolean autoRestart = ConfigProvider.getBoolean("AutoRestart", true)
            && !ServerUtils.isManualStop && longEnough;
        ServerUtils.isManualStop = false;
        session = null;
        notifyStateChanged();
        if (autoRestart) {
            logLine("[ZenithServer] 10 秒后自动重启...");
            mainHandler.postDelayed(() -> {
                if (!isRunning()) {
                    logLine("[ZenithServer] 正在自动重启...");
                    ServerUtils.runServer();
                }
            }, 10000);
        } else {
            if (!ServerUtils.isRestarting()) MainActivity.postStopService();
        }
    }
    @Override public void onCopyTextToClipboard(TerminalSession session, String text) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("ZenithServer_ConsoleLog", text));
    }
    @Override public void onPasteTextFromClipboard(TerminalSession session) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard.hasPrimaryClip()) {
            CharSequence text = clipboard.getPrimaryClip().getItemAt(0).coerceToText(context);
            if (text != null) session.write(text.toString());
        }
    }
    @Override public void onBell(TerminalSession session) { }
    @Override public void onColorsChanged(TerminalSession session) { onTextChanged(session); }
    @Override public void onTerminalCursorStateChange(boolean state) { }
    @Override public Integer getTerminalCursorStyle() { return TerminalEmulator.TERMINAL_CURSOR_STYLE_BLOCK; }

    @Override public float onScale(float scale) { return Math.max(0.5f, Math.min(scale, 3.0f)); }
    @Override public void onSingleTapUp(MotionEvent event) {
        if (terminalView == null) return;
        terminalView.requestFocus();
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        imm.showSoftInput(terminalView, InputMethodManager.SHOW_IMPLICIT);
    }
    @Override public boolean shouldBackButtonBeMappedToEscape() { return false; }
    @Override public boolean shouldEnforceCharBasedInput() { return false; }
    @Override public boolean shouldUseCtrlSpaceWorkaround() { return false; }
    @Override public boolean isTerminalViewSelected() { return terminalView != null && terminalView.hasFocus(); }
    @Override public void copyModeChanged(boolean copyMode) { }
    @Override public boolean onKeyDown(int keyCode, KeyEvent event, TerminalSession session) { return false; }
    @Override public boolean onKeyUp(int keyCode, KeyEvent event) { return false; }
    @Override public boolean onLongPress(MotionEvent event) { return false; }
    @Override public boolean readControlKey() { return false; }
    @Override public boolean readAltKey() { return false; }
    @Override public boolean readShiftKey() { return false; }
    @Override public boolean readFnKey() { return false; }
    @Override public boolean onCodePoint(int codePoint, boolean ctrlDown, TerminalSession session) { return false; }

    @Override public void onEmulatorSet() { }
    @Override public void logError(String tag, String message) { Log.e(tag, message); }
    @Override public void logWarn(String tag, String message) { Log.w(tag, message); }
    @Override public void logInfo(String tag, String message) { Log.i(tag, message); }
    @Override public void logDebug(String tag, String message) { Log.d(tag, message); }
    @Override public void logVerbose(String tag, String message) { Log.v(tag, message); }
    @Override public void logStackTraceWithMessage(String tag, String message, Exception e) { Log.e(tag, message, e); }
    @Override public void logStackTrace(String tag, Exception e) { Log.e(tag, "Terminal error", e); }
}
