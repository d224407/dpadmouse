package app.dpadmouse.shell;

/** Output of a process spawned by the Shizuku user service. */
oneway interface IShellCallback {
    void onOutput(String text);
    void onExit(int code);
}
