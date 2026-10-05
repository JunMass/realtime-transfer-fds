/* Local regression for CVE-2026-85091; uses zlib's internal state in a build
 * check only. The unpatched 1.3.2 source must fail with exit 42. */
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <unistd.h>
#include "gzguts.h"

int main(void) {
    int fds[2];
    unsigned char fill[4096] = {0};
    static unsigned char input[1048576];
    unsigned int random = 0x12345678U;
    unsigned int i;
    int accepted;
    ssize_t written;
    gzFile file;
    gz_statep state;

    if (pipe(fds) != 0 ||
        fcntl(fds[1], F_SETFL, O_NONBLOCK) != 0) return 2;
    while ((written = write(fds[1], fill, sizeof(fill))) > 0) {}
    if (written != -1 || (errno != EAGAIN && errno != EWOULDBLOCK)) return 3;
    file = gzdopen(fds[1], "wN");
    if (file == NULL) return 4;
    if (gzbuffer(file, 8192) != 0) return 4;
    /* Incompressible input forces output into the already-full pipe. */
    for (i = 0; i < sizeof(input); i++) {
        random ^= random << 13;
        random ^= random >> 17;
        random ^= random << 5;
        input[i] = (unsigned char)random;
    }
    accepted = gzwrite(file, input, sizeof(input));
    if (accepted < 0 || accepted == sizeof(input)) {
        fprintf(stderr, "Expected partial/blocked write, accepted=%d\n", accepted);
        return 5;
    }
    state = (gz_statep)file;
    if (!state->again) {
        fprintf(stderr, "Expected nonblocking EAGAIN state\n");
        return 6;
    }
    if (state->strm.avail_in != 0 || state->strm.next_in != state->in) {
        fprintf(stderr, "stale external gzwrite input after EAGAIN\n");
        return 42;
    }
    (void)gzclose(file);
    close(fds[0]);
    puts("NONBLOCKING_REGRESSION_OK");
    return 0;
}
