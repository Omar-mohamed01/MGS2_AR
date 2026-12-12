#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <inttypes.h>

static uint8_t *find_g_mem(void) {
    FILE *f = fopen("/proc/self/maps", "r");
    if (!f) return NULL;
    char line[512];
    uint8_t *found = NULL;
    while (fgets(line, sizeof(line), f)) {
        unsigned long long start = 0, end = 0;
        char perms[8] = {0};
        if (sscanf(line, "%llx-%llx %7s", &start, &end, perms) == 3) {
            unsigned long long sz = end - start;
            /* memoria.c: mmap 4GB PROT_NONE, mprotect(g_mem + 0x10000, 4GB - 0x20000, RW) */
            if (perms[0] == 'r' && perms[1] == 'w' && sz == 0xFFFE0000ULL) {
                found = (uint8_t *)(uintptr_t)(start - 0x10000ULL);
                break;
            }
        }
    }
    fclose(f);
    return found;
}

JNIEXPORT jboolean JNICALL
Java_com_nvidia_forge_ArranqueTelaCheiaMGS2HD_nativeDumpRam(JNIEnv *env, jclass cls, jstring jpath) {
    (void)cls;
    uint8_t *g_mem = find_g_mem();
    if (!g_mem) return JNI_FALSE;

    const char *path = (*env)->GetStringUTFChars(env, jpath, NULL);
    if (!path) return JNI_FALSE;

    FILE *out = fopen(path, "wb");
    (*env)->ReleaseStringUTFChars(env, jpath, path);
    if (!out) return JNI_FALSE;

    /* Static data + BSS region: 0x00f00000 .. 0x04000000 (49 MB) */
    const uint32_t start_off = 0x00f00000u;
    const uint32_t size = 0x04000000u - start_off;
    size_t written = fwrite(g_mem + start_off, 1, size, out);
    fclose(out);
    return (written == size) ? JNI_TRUE : JNI_FALSE;
}
