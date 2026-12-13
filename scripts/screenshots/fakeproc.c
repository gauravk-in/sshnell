/* Demo-only: a low-CPU process with a chosen name, so htop and the monitor widget show a realistic server. */
#include <stdlib.h>
#include <string.h>
#include <sys/prctl.h>
#include <time.h>
#include <unistd.h>

static long now_ms(void) {
    struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t);
    return t.tv_sec * 1000L + t.tv_nsec / 1000000L;
}

int main(int argc, char **argv) {
    if (argc < 4) return 1;
    char comm[16], cmdline[256];
    strncpy(comm, argv[1], 15); comm[15] = 0;
    strncpy(cmdline, argv[2], 255); cmdline[255] = 0;
    int duty = atoi(argv[3]);
    size_t total = 0;
    for (int i = 0; i < argc; i++) total += strlen(argv[i]) + 1;
    memset(argv[0], 0, total);
    strncpy(argv[0], cmdline, total - 1);
    prctl(PR_SET_NAME, comm, 0, 0, 0);
    volatile unsigned long x = 0;
    for (;;) {
        long end = now_ms() + duty;
        while (now_ms() < end) x++;
        usleep((100 - duty) * 1000);
    }
}
