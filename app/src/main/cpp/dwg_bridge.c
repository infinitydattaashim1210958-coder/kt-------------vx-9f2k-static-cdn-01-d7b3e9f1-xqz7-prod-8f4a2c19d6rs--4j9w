/*
 * Swadhyay Dockyard — GNU LibreDWG JNI Bridge (GPL-3.0-or-later)
 *
 * Converts binary AutoCAD .dwg files (R13 through R2018+) into ASCII .dxf so
 * DockyardOfficeCadPdfAEngine.dxfToPdf() can render true lossless vector lines,
 * arcs, circles, polylines, layers, and text annotations 100% offline.
 */

#ifdef HAVE_LIBREDWG
#include "config.h"
#include "dwg.h"
#include "dwg_api.h"
#include "common.h"
#include "bits.h"
#include "out_dxf.h"
#endif

#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <android/log.h>

#define DWG_BRIDGE_TAG "SwadhyayDwgBridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, DWG_BRIDGE_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, DWG_BRIDGE_TAG, __VA_ARGS__)

JNIEXPORT jboolean JNICALL
Java_com_kyronix_swadhyaa_data_artefact_DockyardOfficeCadPdfAEngine_isLibreDwgAvailableNative(
        JNIEnv* env, jobject thiz) {
    (void)env;
    (void)thiz;
#ifdef HAVE_LIBREDWG
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_kyronix_swadhyaa_data_artefact_DockyardOfficeCadPdfAEngine_convertDwgToDxfNative(
        JNIEnv* env, jobject thiz, jstring inputDwgPath, jstring outputDxfPath) {
    (void)thiz;
#ifndef HAVE_LIBREDWG
    (void)env;
    (void)inputDwgPath;
    (void)outputDxfPath;
    LOGE("libdwg_bridge built without LibreDWG; falling back to Kotlin extractor.");
    return JNI_FALSE;
#else
    if (inputDwgPath == NULL || outputDxfPath == NULL) {
        return JNI_FALSE;
    }

    const char* inPath = (*env)->GetStringUTFChars(env, inputDwgPath, NULL);
    const char* outPath = (*env)->GetStringUTFChars(env, outputDxfPath, NULL);
    if (inPath == NULL || outPath == NULL) {
        if (inPath != NULL) (*env)->ReleaseStringUTFChars(env, inputDwgPath, inPath);
        if (outPath != NULL) (*env)->ReleaseStringUTFChars(env, outputDxfPath, outPath);
        return JNI_FALSE;
    }

    Dwg_Data dwg;
    memset(&dwg, 0, sizeof(Dwg_Data));

    int readError = dwg_read_file(inPath, &dwg);
    if (readError >= DWG_ERR_CRITICAL) {
        LOGE("dwg_read_file failed (err=0x%x) for %s", readError, inPath);
        dwg_free(&dwg);
        (*env)->ReleaseStringUTFChars(env, inputDwgPath, inPath);
        (*env)->ReleaseStringUTFChars(env, outputDxfPath, outPath);
        return JNI_FALSE;
    }

    Bit_Chain dat;
    memset(&dat, 0, sizeof(Bit_Chain));
    dat.version = dwg.header.version;
    dat.from_version = dwg.header.from_version;
    dat.codepage = dwg.header.codepage;
    dat.opts = 0;
    dat.fh = fopen(outPath, "wb");
    if (dat.fh == NULL) {
        LOGE("Failed to open output DXF path: %s", outPath);
        dwg_free(&dwg);
        (*env)->ReleaseStringUTFChars(env, inputDwgPath, inPath);
        (*env)->ReleaseStringUTFChars(env, outputDxfPath, outPath);
        return JNI_FALSE;
    }

    int writeError = dwg_write_dxf(&dat, &dwg);

    fclose(dat.fh);
    dat.fh = NULL;
    if (dat.chain != NULL) {
        free(dat.chain);
        dat.chain = NULL;
    }
    dwg_free(&dwg);

    (*env)->ReleaseStringUTFChars(env, inputDwgPath, inPath);
    (*env)->ReleaseStringUTFChars(env, outputDxfPath, outPath);

    if (writeError >= DWG_ERR_CRITICAL) {
        LOGE("dwg_write_dxf failed (err=0x%x)", writeError);
        return JNI_FALSE;
    }

    LOGI("Converted DWG to DXF via GNU LibreDWG (readErr=0x%x, writeErr=0x%x)", readError, writeError);
    return JNI_TRUE;
#endif
}
