package com.termux.terminal;

/**
 * Slimmed-down client interface for the vendored Termux emulator (SSHnell does not use
 * Termux's local-process TerminalSession). Only the callbacks the emulator itself needs.
 */
public interface TerminalSessionClient {
    void onTerminalCursorStateChange(boolean state);
    Integer getTerminalCursorStyle();
    void logError(String tag, String message);
    void logWarn(String tag, String message);
    void logInfo(String tag, String message);
    void logDebug(String tag, String message);
    void logVerbose(String tag, String message);
    void logStackTraceWithMessage(String tag, String message, Exception e);
    void logStackTrace(String tag, Exception e);
}
