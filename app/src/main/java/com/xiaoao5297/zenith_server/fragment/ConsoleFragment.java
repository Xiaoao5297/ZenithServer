package com.xiaoao5297.zenith_server.fragment;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.fragment.app.Fragment;

import com.termux.view.TerminalView;
import com.xiaoao5297.zenith_server.R;
import com.xiaoao5297.zenith_server.activity.MainActivity;
import com.xiaoao5297.zenith_server.utils.ConfigProvider;
import com.xiaoao5297.zenith_server.utils.ServerUtils;
import com.xiaoao5297.zenith_server.utils.TerminalSessionManager;

/** Full-screen Termux terminal backed by the application-owned server PTY. */
public class ConsoleFragment extends Fragment {
    private MainActivity main;
    private TerminalView terminalView;
    private android.content.SharedPreferences.OnSharedPreferenceChangeListener preferenceListener;

    @Override
    public void onAttach(Context context) {
        super.onAttach(context);
        if (!(context instanceof MainActivity)) throw new RuntimeException("Invalid activity attach event.");
        main = (MainActivity) context;
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_console, container, false);
    }

    @Override
    public void onStart() {
        super.onStart();
        terminalView = requireView().findViewById(R.id.terminal_view);
        TerminalSessionManager.attach(terminalView);
        preferenceListener = (preferences, key) -> {
            if ("ConsoleFontSize".equals(key) || "ConsoleFont".equals(key)) {
                TerminalSessionManager.applyPreferences();
            }
        };
        main.getSharedPreferences("config", 0).registerOnSharedPreferenceChangeListener(preferenceListener);
    }

    @Override
    public void onStop() {
        if (preferenceListener != null && main != null) {
            main.getSharedPreferences("config", 0)
                .unregisterOnSharedPreferenceChangeListener(preferenceListener);
            preferenceListener = null;
        }
        if (terminalView != null) {
            TerminalSessionManager.detach(terminalView);
            terminalView = null;
        }
        super.onStop();
    }

    public static String getLogText() {
        return TerminalSessionManager.getTranscriptText();
    }

    public static void clearLog() {
        TerminalSessionManager.clear();
    }

    public static void logLine(String line) {
        TerminalSessionManager.logLine(line);
    }
}
