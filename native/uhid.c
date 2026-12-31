/*
 * uhid: virtual HID mouse straight on /dev/uhid, run as the shell user.
 *
 * Creates the device at start and destroys it on exit. Reports:
 * [1, buttons, dx, dy, wheel, pan] (pan = horizontal scroll) and [2, usage lo, usage hi] (consumer).
 *
 * stdin (one command per line):
 *   M <buttons> <dx> <dy> <wheel> <pan>   input report (deltas -127..127)
 *   C <usage>                             consumer key press + release
 *   Q                                     quit
 * stdout:
 *   READY | ERR <msg>
 *
 * Exits on stdin EOF or SIGTERM/SIGHUP/SIGINT, removing the device.
 */
#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <linux/input.h>
#include <linux/uhid.h>
#include <poll.h>
#include <signal.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

static const unsigned char DESC[] = {
    0x05, 0x01,       /* Usage Page (Generic Desktop) */
    0x09, 0x02,       /* Usage (Mouse) */
    0xA1, 0x01,       /* Collection (Application) */
    0x85, 0x01,       /*   Report ID (1) */
    0x09, 0x01,       /*   Usage (Pointer) */
    0xA1, 0x00,       /*   Collection (Physical) */
    0x05, 0x09,       /*     Usage Page (Button) */
    0x19, 0x01,       /*     Usage Minimum (1) */
    0x29, 0x03,       /*     Usage Maximum (3) */
    0x15, 0x00,       /*     Logical Minimum (0) */
    0x25, 0x01,       /*     Logical Maximum (1) */
    0x95, 0x03,       /*     Report Count (3) */
    0x75, 0x01,       /*     Report Size (1) */
    0x81, 0x02,       /*     Input (Data, Var, Abs) */
    0x95, 0x01,       /*     Report Count (1) */
    0x75, 0x05,       /*     Report Size (5) */
    0x81, 0x01,       /*     Input (Const) padding */
    0x05, 0x01,       /*     Usage Page (Generic Desktop) */
    0x09, 0x30,       /*     Usage (X) */
    0x09, 0x31,       /*     Usage (Y) */
    0x09, 0x38,       /*     Usage (Wheel) */
    0x15, 0x81,       /*     Logical Minimum (-127) */
    0x25, 0x7F,       /*     Logical Maximum (127) */
    0x75, 0x08,       /*     Report Size (8) */
    0x95, 0x03,       /*     Report Count (3) */
    0x81, 0x06,       /*     Input (Data, Var, Rel) */
    0x05, 0x0C,       /*     Usage Page (Consumer) */
    0x0A, 0x38, 0x02, /*     Usage (AC Pan) */
    0x95, 0x01,       /*     Report Count (1) */
    0x81, 0x06,       /*     Input (Data, Var, Rel) */
    0xC0,             /*   End Collection */
    0xC0,             /* End Collection */
    0x05, 0x0C,       /* Usage Page (Consumer) */
    0x09, 0x01,       /* Usage (Consumer Control) */
    0xA1, 0x01,       /* Collection (Application) */
    0x85, 0x02,       /*   Report ID (2) */
    0x15, 0x00,       /*   Logical Minimum (0) */
    0x26, 0xFF, 0x03, /*   Logical Maximum (1023) */
    0x19, 0x00,       /*   Usage Minimum (0) */
    0x2A, 0xFF, 0x03, /*   Usage Maximum (1023) */
    0x75, 0x10,       /*   Report Size (16) */
    0x95, 0x01,       /*   Report Count (1) */
    0x81, 0x00,       /*   Input (Data, Array, Abs) */
    0xC0              /* End Collection */
};

static int fd = -1;
static volatile sig_atomic_t stop;

static void on_signal(int sig) {
    (void)sig;
    stop = 1;
}

static void fail(const char *what) {
    printf("ERR %s: %s\n", what, strerror(errno));
    fflush(stdout);
    exit(1);
}

static int create(void) {
    static struct uhid_event ev;
    memset(&ev, 0, sizeof ev);
    ev.type = UHID_CREATE2;
    snprintf((char *)ev.u.create2.name, sizeof ev.u.create2.name, "DpadMouse Virtual Mouse");
    ev.u.create2.rd_size = sizeof DESC;
    ev.u.create2.bus = BUS_USB;
    memcpy(ev.u.create2.rd_data, DESC, sizeof DESC);
    return write(fd, &ev, sizeof ev) == (ssize_t)sizeof ev ? 0 : -1;
}

static int clamp(int v) {
    return v < -127 ? -127 : v > 127 ? 127 : v;
}

static void send_input(const unsigned char *data, unsigned short size) {
    static struct uhid_event ev;
    ev.type = UHID_INPUT2;
    ev.u.input2.size = size;
    memcpy(ev.u.input2.data, data, size);
    size_t len = offsetof(struct uhid_event, u.input2.data) + size;
    if (write(fd, &ev, len) != (ssize_t)len && errno != EAGAIN) fail("write report");
}

static void report(int b, int dx, int dy, int wheel, int pan) {
    const unsigned char d[6] = {1, (unsigned char)(b & 7), (unsigned char)clamp(dx), (unsigned char)clamp(dy),
                                (unsigned char)clamp(wheel), (unsigned char)clamp(pan)};
    send_input(d, sizeof d);
}

/* One press and release of a consumer usage (Home, Back, volume). */
static void consumer(int usage) {
    const unsigned char down[3] = {2, (unsigned char)(usage & 0xFF), (unsigned char)((usage >> 8) & 3)};
    const unsigned char up[3] = {2, 0, 0};
    send_input(down, sizeof down);
    send_input(up, sizeof up);
}

/* The kernel queues START/OPEN/CLOSE/GET_REPORT...; read them so nothing piles up. */
static void drain(void) {
    static struct uhid_event ev;
    while (read(fd, &ev, sizeof ev) > 0) {
        struct uhid_event r;
        memset(&r, 0, sizeof r);
        if (ev.type == UHID_GET_REPORT) {
            r.type = UHID_GET_REPORT_REPLY;
            r.u.get_report_reply.id = ev.u.get_report.id;
            r.u.get_report_reply.err = EIO;
        } else if (ev.type == UHID_SET_REPORT) {
            r.type = UHID_SET_REPORT_REPLY;
            r.u.set_report_reply.id = ev.u.set_report.id;
            r.u.set_report_reply.err = EIO;
        } else {
            continue;
        }
        if (write(fd, &r, sizeof r) < 0) { /* the device is going away */ }
    }
}

static void handle(const char *line) {
    if (line[0] == 'Q') {
        stop = 1;
        return;
    }
    int v[5];
    if (line[0] == 'M' && sscanf(line + 1, "%d %d %d %d %d", &v[0], &v[1], &v[2], &v[3], &v[4]) == 5)
        report(v[0], v[1], v[2], v[3], v[4]);
    else if (line[0] == 'C' && sscanf(line + 1, "%d", &v[0]) == 1)
        consumer(v[0]);
}

int main(void) {
    struct sigaction sa;
    memset(&sa, 0, sizeof sa);
    sa.sa_handler = on_signal;
    sigaction(SIGTERM, &sa, NULL);
    sigaction(SIGHUP, &sa, NULL);
    sigaction(SIGINT, &sa, NULL);
    /* Blocked except inside ppoll(), so a signal can't slip in between the quit check and the wait. */
    sigset_t block, waiting;
    sigemptyset(&block);
    sigaddset(&block, SIGTERM);
    sigaddset(&block, SIGHUP);
    sigaddset(&block, SIGINT);
    sigprocmask(SIG_BLOCK, &block, NULL);
    sigemptyset(&waiting);
    signal(SIGPIPE, SIG_IGN);

    fd = open("/dev/uhid", O_RDWR | O_CLOEXEC | O_NONBLOCK);
    if (fd < 0) fail("open /dev/uhid");
    if (create() < 0) fail("create device");
    puts("READY");
    fflush(stdout);

    struct pollfd p[2] = {{0, POLLIN, 0}, {fd, POLLIN, 0}};
    char buf[512];
    size_t len = 0;
    while (!stop) {
        if (ppoll(p, 2, NULL, &waiting) < 0) {
            if (errno == EINTR) continue;
            break;
        }
        if (p[1].revents & POLLIN) drain();
        if (p[0].revents & (POLLIN | POLLHUP)) {
            ssize_t n = read(0, buf + len, sizeof buf - len - 1);
            if (n <= 0) break; /* stdin closed */
            len += (size_t)n;
            size_t start = 0;
            for (size_t i = 0; i < len; i++) {
                if (buf[i] != '\n') continue;
                buf[i] = 0;
                handle(buf + start);
                start = i + 1;
            }
            memmove(buf, buf + start, len - start);
            len -= start;
            if (len >= sizeof buf - 1) len = 0; /* overlong garbage */
        }
    }

    static struct uhid_event ev;
    ev.type = UHID_DESTROY;
    if (write(fd, &ev, sizeof ev) < 0) { /* already gone */ }
    close(fd);
    return 0;
}
