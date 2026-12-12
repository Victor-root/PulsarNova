package com.supernova.launcher.tv;

// Runs one command as the shell user, in the process Shizuku starts for
// TvShellService. Returns the exit code, a newline, then what it printed.
interface ITvShell {
    String run(in String[] command) = 1;

    // Shizuku calls this transaction when the service is unbound.
    void destroy() = 16777114;
}
