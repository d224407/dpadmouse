package app.dpadmouse.shell;

import app.dpadmouse.shell.IShellCallback;

/** Runs commands as the shell user inside the Shizuku user service process. */
interface IShellService {
    void destroy() = 16777114;
    String exec(String command, long timeoutMs) = 1;
    int spawn(String command, IShellCallback callback) = 2;
    void write(int id, in byte[] data) = 3;
    void kill(int id) = 4;
    void push(String path, in byte[] data) = 5;
}
