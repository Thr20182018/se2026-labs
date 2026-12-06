#include <assert.h>
#include <stdio.h>

/* Length of the intersection of two half-open time intervals. */
static int overlap(int a_start, int a_end, int b_start, int b_end) {
    int start = a_start > b_start ? a_start : b_start;
    int end = a_end < b_end ? a_end : b_end;
    return end - start;
}

int main(void) {
    unsigned char slots[4];
    if (fread(slots, 1, sizeof(slots), stdin) != sizeof(slots)) {
        return 0;
    }
    for (size_t i = 0; i < sizeof(slots); ++i) {
        if (slots[i] < '0' || slots[i] > '9') {
            return 0;
        }
        slots[i] -= '0';
    }
    if (slots[0] >= slots[1] || slots[2] >= slots[3]) {
        return 0;
    }

    int length = overlap(slots[0], slots[1], slots[2], slots[3]);
    printf("[%u,%u) and [%u,%u): overlap = %d\n",
           (unsigned)slots[0], (unsigned)slots[1],
           (unsigned)slots[2], (unsigned)slots[3], length);
    fflush(stdout);
    assert(length >= 0);
    return 0;
}
