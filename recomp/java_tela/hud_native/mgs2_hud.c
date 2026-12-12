#include <jni.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

static uint8_t *g_cached_mem = NULL;

static uint8_t *find_g_mem(void) {
    if (g_cached_mem) return g_cached_mem;
    FILE *f = fopen("/proc/self/maps", "r");
    if (!f) return NULL;
    char line[512];
    while (fgets(line, sizeof(line), f)) {
        unsigned long long start = 0, end = 0;
        char perms[8] = {0};
        if (sscanf(line, "%llx-%llx %7s", &start, &end, perms) == 3) {
            unsigned long long sz = end - start;
            if (perms[0] == 'r' && perms[1] == 'w' && sz == 0xFFFE0000ULL) {
                g_cached_mem = (uint8_t *)(uintptr_t)(start - 0x10000ULL);
                break;
            }
        }
    }
    fclose(f);
    return g_cached_mem;
}

static inline uint32_t read_u32(uint8_t *g, uint32_t addr) {
    uint32_t v = 0;
    memcpy(&v, g + addr, sizeof(v));
    return v;
}

/*
 * Returns MGS2 Dynamic HUD mode:
 *   0 = EXPLORATION
 *   1 = ARMED_AIM (1st-P / Aiming)
 *   2 = WALL_HANG (Wall cover / Hanging)
 *   3 = CODEC_MENU (Codec / Menus)
 *   4 = CUTSCENE
 */
JNIEXPORT jint JNICALL
Java_com_nvidia_forge_ControleNaTela_nativeGetHudMode(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    uint8_t *g = find_g_mem();
    if (!g) return 0;

    uint32_t cut   = read_u32(g, 0x03B52DBCu);
    uint32_t codec = read_u32(g, 0x03B52DB8u);
    uint32_t wall  = read_u32(g, 0x03B53274u);
    uint32_t aim   = read_u32(g, 0x03B52C28u);

    if (cut != 0)   return 4;
    if (codec != 0) return 3;
    if (wall != 0)  return 2;
    if (aim != 0)   return 1;
    return 0;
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
    const uint32_t start_off = 0x00f00000u;
    const uint32_t size = 0x04000000u - start_off;
    size_t written = fwrite(g_mem + start_off, 1, size, out);
    fclose(out);
    return (written == size) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_nvidia_forge_ControleNaTela_nativeGetHudDebug(JNIEnv *env, jclass cls) {
    (void)cls;
    uint8_t *g = find_g_mem();
    if (!g) return (*env)->NewStringUTF(env, "g_mem=NULL");
    char buf[192];
    snprintf(buf, sizeof(buf),
        "c:%u/%u/%u r:%u/%u/%u w:%u/%u/%u a:%u/%u/%u",
        read_u32(g, 0x03B52DBCu), read_u32(g, 0x03B52D14u), read_u32(g, 0x02BC16F4u),
        read_u32(g, 0x03B52DB8u), read_u32(g, 0x03B52D00u), read_u32(g, 0x03B52F88u),
        read_u32(g, 0x03B53274u), read_u32(g, 0x03B527ECu), read_u32(g, 0x03B41304u),
        read_u32(g, 0x03B52C28u), read_u32(g, 0x03B532B0u), read_u32(g, 0x03B40C10u));
    return (*env)->NewStringUTF(env, buf);
}
