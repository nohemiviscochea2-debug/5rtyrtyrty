#include "kubelaunch_bridge.h"

#include <stdlib.h>
#include <string.h>
#include <pthread.h>

// Puente framebuffer para diálogos AWT / Caciocavallo (instaladores .jar Forge, Fabric, NeoForge)
static pthread_mutex_t g_awt_mutex = PTHREAD_MUTEX_INITIALIZER;
static int32_t* g_awt_framebuffer = NULL;
static int32_t g_awt_width = 0;
static int32_t g_awt_height = 0;

JNIEXPORT void JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeAwtResize(
    JNIEnv* env, jobject thiz, jint width, jint height
) {
    (void)env; (void)thiz;
    if (width <= 0 || height <= 0) return;
    pthread_mutex_lock(&g_awt_mutex);
    int32_t* next = (int32_t*)calloc((size_t)width * (size_t)height, sizeof(int32_t));
    if (next) {
        free(g_awt_framebuffer);
        g_awt_framebuffer = next;
        g_awt_width = width;
        g_awt_height = height;
    }
    pthread_mutex_unlock(&g_awt_mutex);
}

JNIEXPORT jintArray JNICALL
Java_com_example_nativebridge_NativeLauncherBridge_nativeAwtGetFrame(JNIEnv* env, jobject thiz) {
    (void)thiz;
    pthread_mutex_lock(&g_awt_mutex);
    if (!g_awt_framebuffer || g_awt_width <= 0 || g_awt_height <= 0) {
        pthread_mutex_unlock(&g_awt_mutex);
        return NULL;
    }
    jsize len = (jsize)(g_awt_width * g_awt_height);
    jintArray arr = (*env)->NewIntArray(env, len);
    if (arr) {
        (*env)->SetIntArrayRegion(env, arr, 0, len, g_awt_framebuffer);
    }
    pthread_mutex_unlock(&g_awt_mutex);
    return arr;
}
