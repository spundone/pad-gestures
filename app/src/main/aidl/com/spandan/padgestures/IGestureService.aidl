package com.spandan.padgestures;

import com.spandan.padgestures.IGestureListener;

interface IGestureService {
    // Shizuku calls this transaction to tear the service down.
    void destroy() = 16777114;

    /** Applies the config and starts reading the touchscreen. Returns a status line. */
    String start(String configJson) = 1;
    void stop() = 2;
    void updateConfig(String configJson) = 3;
    void setListener(IGestureListener listener) = 4;
    boolean isRunning() = 5;
    String status() = 6;
    void performAction(String actionName) = 7;
}
