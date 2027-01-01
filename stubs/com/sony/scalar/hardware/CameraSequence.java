package com.sony.scalar.hardware;
public class CameraSequence {
public static final com.sony.scalar.hardware.CameraSequence open(com.sony.scalar.hardware.CameraEx a0) { throw new RuntimeException(); }
public final com.sony.scalar.hardware.CameraEx getCameraEx() { throw new RuntimeException(); }
public final com.sony.scalar.hardware.CameraSequence.PreviewPluginResult getPreviewPluginResult() { throw new RuntimeException(); }
public final com.sony.scalar.hardware.CameraSequence.PreviewSequenceFrameInfo getPreviewSequenceFrameInfo() { throw new RuntimeException(); }
public final com.sony.scalar.hardware.DeviceMemory[] getPreviewSequenceFrames(int a0) { throw new RuntimeException(); }
public final boolean isSplitExposureSupported() { throw new RuntimeException(); }
public final void release() { throw new RuntimeException(); }
public final void setDebugCallback(com.sony.scalar.hardware.CameraSequence.DebugCallback a0) { throw new RuntimeException(); }
public final void setOneShotPreviewPluginCallback(com.sony.scalar.hardware.CameraSequence.PreviewPluginCallback a0) { throw new RuntimeException(); }
public final void setReleaseLock(boolean a0) { throw new RuntimeException(); }
public final void setShutterSequenceCallback(com.sony.scalar.hardware.CameraSequence.ShutterSequenceCallback a0) { throw new RuntimeException(); }
public final void setShutterSequenceCallback(com.sony.scalar.hardware.CameraSequence.ShutterSequenceCallback a0, com.sony.scalar.hardware.CameraSequence.Options a1) { throw new RuntimeException(); }
public final void setSplitShutterSequenceCallback(com.sony.scalar.hardware.CameraSequence.SplitShutterSequenceCallback a0) { throw new RuntimeException(); }
public final void setSplitShutterSequenceCallback(com.sony.scalar.hardware.CameraSequence.SplitShutterSequenceCallback a0, com.sony.scalar.hardware.CameraSequence.Options a1) { throw new RuntimeException(); }
public final void startPreviewSequence(com.sony.scalar.hardware.CameraSequence.Options a0) { throw new RuntimeException(); }
public final void stopPreviewSequence() { throw new RuntimeException(); }
public final void storeImage(com.sony.scalar.hardware.CameraSequence.RawData a0, boolean a1) { throw new RuntimeException(); }
public final void storeImage(com.sony.scalar.hardware.CameraSequence.RawData a0, boolean a1, boolean a2) { throw new RuntimeException(); }
public final java.lang.Object testCommand(int a0, int a1, int a2, java.lang.Object a3) { throw new RuntimeException(); }
public final void updatePreviewSequence(com.sony.scalar.hardware.CameraSequence.Options a0) { throw new RuntimeException(); }
public static class PreviewSequenceFrameInfo {
public byte[] detailData;
public PreviewSequenceFrameInfo() {}
}
public static class RawDataInfo {
public int canvasSizeX;
public int canvasSizeY;
public int clpB;
public int clpGb;
public int clpGr;
public int clpOfst;
public int clpR;
public int compMode;
public int ddithOn;
public int ddithRstmod;
public int decompMode;
public int dithOn;
public int dithRstmod;
public int dp0;
public int dp1;
public int dp2;
public int dp3;
public int dth0;
public int dth1;
public int dth2;
public int dth3;
public int expBit;
public int firstColor;
public int marginOffsetX;
public int marginOffsetY;
public int marginSizeX;
public int marginSizeY;
public int p0;
public int p1;
public int p2;
public int p3;
public int rndBit;
public int th0;
public int th1;
public int th2;
public int th3;
public long unitDataOffset;
public int validOffsetX;
public int validOffsetY;
public int validSizeX;
public int validSizeY;
public int wbB;
public int wbR;
public RawDataInfo() {}
}
public static class ArtEffectDevelopFilter extends com.sony.scalar.hardware.CameraSequence.BaseDevelopFilter {
public static final int EFFECT_LEVEL_1 = 1;
public static final int EFFECT_LEVEL_2 = 2;
public static final int EFFECT_LEVEL_3 = 3;
public static final int EFFECT_LEVEL_UNKNOWN = 0;
public ArtEffectDevelopFilter() {}
public  int getEffectLevel() { throw new RuntimeException(); }
public  boolean isProtectMode() { throw new RuntimeException(); }
public  void setEffectLevel(int a0) { throw new RuntimeException(); }
public  void setProtectMode(boolean a0) { throw new RuntimeException(); }
}
public static class DefaultDevelopFilter extends com.sony.scalar.hardware.CameraSequence.BaseDevelopFilter {
public DefaultDevelopFilter() {}
public  boolean isRawFileStoreEnabled() { throw new RuntimeException(); }
public  void setRawFileStoreEnabled(boolean a0) { throw new RuntimeException(); }
}
public static class Options {
public static final java.lang.String AUTO_RELEASE_LOCK_ENABLED = "AUTO_RELEASE_LOCK_ENABLED";
public static final java.lang.String DETECTION_OFF = "DETECTION_OFF";
public static final java.lang.String EXPOSURE_COUNT = "EXPOSURE_COUNT";
public static final java.lang.String INTERIM_PRE_REVIEW_ENABLED = "INTERIM_PRE_REVIEW_ENABLED";
public static final java.lang.String JPEG_COMPRESS_MAX_SIZE = "JPEG_COMPRESS_MAX_SIZE";
public static final java.lang.String JPEG_COMPRESS_QUALITY_PARAM_1 = "JPEG_COMPRESS_QUALITY_PARAM_1";
public static final java.lang.String JPEG_COMPRESS_QUALITY_PARAM_2 = "JPEG_COMPRESS_QUALITY_PARAM_2";
public static final java.lang.String JPEG_COMPRESS_QUALITY_PARAM_3 = "JPEG_COMPRESS_QUALITY_PARAM_3";
public static final java.lang.String JPEG_COMPRESS_QUALITY_PARAM_4 = "JPEG_COMPRESS_QUALITY_PARAM_4";
public static final java.lang.String JPEG_COMPRESS_QUALITY_PARAM_5 = "JPEG_COMPRESS_QUALITY_PARAM_5";
public static final java.lang.String JPEG_COMPRESS_QUALITY_PARAM_6 = "JPEG_COMPRESS_QUALITY_PARAM_6";
public static final java.lang.String JPEG_COMPRESS_QUALITY_PARAM_7 = "JPEG_COMPRESS_QUALITY_PARAM_7";
public static final java.lang.String JPEG_COMPRESS_QUALITY_PARAM_8 = "JPEG_COMPRESS_QUALITY_PARAM_8";
public static final java.lang.String JPEG_COMPRESS_RATE_DENOM = "JPEG_COMPRESS_RATE_DENOM";
public static final java.lang.String MEMORY_MAP_FILE = "MEMORY_MAP_FILE";
public static final java.lang.String PARSE_RAW_INFO = "PARSE_RAW_INFO";
public static final java.lang.String PREVIEW_DEBUG_NOTIFY_ENABLED = "PREVIEW_DEBUG_NOTIFY_ENABLED";
public static final java.lang.String PREVIEW_FRAME_FORMAT = "PREVIEW_FRAME_FORMAT";
public static final java.lang.String PREVIEW_FRAME_HEIGHT = "PREVIEW_FRAME_HEIGHT";
public static final java.lang.String PREVIEW_FRAME_INFO_VERSION = "PREVIEW_FRAME_INFO_VERSION";
public static final java.lang.String PREVIEW_FRAME_MAX_NUM = "PREVIEW_FRAME_MAX_NUM";
public static final java.lang.String PREVIEW_FRAME_RATE = "PREVIEW_FRAME_RATE";
public static final java.lang.String PREVIEW_FRAME_WIDTH = "PREVIEW_FRAME_WIDTH";
public static final java.lang.String PREVIEW_PLUGIN_NOTIFY_MASK = "PREVIEW_PLUGIN_NOTIFY_MASK";
public static final java.lang.String PREVIEW_PLUGIN_OUTPUT_ENABLED = "PREVIEW_PLUGIN_OUTPUT_ENABLED";
public static final java.lang.String PREVIEW_PLUGIN_RECORD_ENABLED = "PREVIEW_PLUGIN_RECORD_ENABLED";
public static final java.lang.String RECORD_COUNT = "RECORD_COUNT";
public static final java.lang.String SPLIT_EXPOSURE_COUNT_LIMIT = "SPLIT_EXPOSURE_COUNT_LIMIT";
public static final java.lang.String SPLIT_EXPOSURE_INTERVAL = "SPLIT_EXPOSURE_INTERVAL";
public Options() {}
public  void setOption(java.lang.String a0, int a1) { throw new RuntimeException(); }
public  void setOption(java.lang.String a0, java.lang.String a1) { throw new RuntimeException(); }
public  void setOption(java.lang.String a0, boolean a1) { throw new RuntimeException(); }
}
public static class SplitExposureProgressInfo {
public int eventId;
public int exposureTime;
public java.lang.String status;
public java.lang.String type;
}
public static class RawRawAdditionNRDevelopFilter extends com.sony.scalar.hardware.CameraSequence.BaseDevelopFilter {
public RawRawAdditionNRDevelopFilter() {}
public  boolean getLastFlag() { throw new RuntimeException(); }
public  void setLastFlag(boolean a0) { throw new RuntimeException(); }
}
public static interface DebugCallback {
public static final int DEBUG_ERROR_PREVIEW_FATAL = 1;
public static final int DEBUG_ERROR_UNKNOWN = 0;
void onDebugError(int a0, int a1, com.sony.scalar.hardware.CameraSequence a2);
}
public static class RawData extends com.sony.scalar.hardware.DeviceMemory {
public  com.sony.scalar.hardware.CameraSequence.RawDataInfo getRawDataInfo() { throw new RuntimeException(); }
}
public static interface PreviewPluginCallback {
void onPreviewPluginNotify(com.sony.scalar.hardware.CameraSequence.PreviewPluginResult a0, com.sony.scalar.hardware.CameraSequence a1);
}
public static class PreviewPluginResult {
public byte[] analyzedData;
public PreviewPluginResult() {}
}
public static interface SplitShutterSequenceCallback {
public static final java.lang.String CONTINUE = "CONTINUE";
public static final java.lang.String DARK = "DARK";
public static final java.lang.String END = "END";
public static final java.lang.String ERROR = "ERROR";
public static final java.lang.String INTERRUPT = "INTERRUPT";
public static final java.lang.String SCENE = "SCENE";
void onSplitShutterSequence(com.sony.scalar.hardware.CameraSequence.RawData a0, com.sony.scalar.hardware.CameraSequence.SplitExposureProgressInfo a1, com.sony.scalar.hardware.CameraSequence a2);
}
public static class SimpleDevelopFilter extends com.sony.scalar.hardware.CameraSequence.BaseDevelopFilter {
public SimpleDevelopFilter() {}
}
public static class BaseDevelopFilter {
public BaseDevelopFilter() {}
public  void addSource(com.sony.scalar.hardware.CameraSequence.RawData a0) { throw new RuntimeException(); }
public  void addSource(com.sony.scalar.hardware.CameraSequence.RawData a0, boolean a1) { throw new RuntimeException(); }
public  void setSource(int a0, com.sony.scalar.hardware.CameraSequence.RawData a1, boolean a2) { throw new RuntimeException(); }
public  void setSource(com.sony.scalar.hardware.CameraSequence.RawData a0) { throw new RuntimeException(); }
public  void setSource(com.sony.scalar.hardware.CameraSequence.RawData a0, boolean a1) { throw new RuntimeException(); }
}
public static class RichtoneMonochromeDevelopFilter extends com.sony.scalar.hardware.CameraSequence.BaseDevelopFilter {
public RichtoneMonochromeDevelopFilter() {}
public  boolean isProtectMode() { throw new RuntimeException(); }
public  void setProtectMode(boolean a0) { throw new RuntimeException(); }
}
public static class HDRDevelopFilter extends com.sony.scalar.hardware.CameraSequence.BaseDevelopFilter {
public HDRDevelopFilter() {}
public  boolean isProtectMode() { throw new RuntimeException(); }
public  void setProtectMode(boolean a0) { throw new RuntimeException(); }
}
public static class RawImgAdditionNRDevelopFilter extends com.sony.scalar.hardware.CameraSequence.BaseDevelopFilter {
public RawImgAdditionNRDevelopFilter() {}
public  boolean getLastFlag() { throw new RuntimeException(); }
public  void setLastFlag(boolean a0) { throw new RuntimeException(); }
}
public static class YcDataInfo {
public int wbB;
public int wbR;
public YcDataInfo() {}
}
public static interface ShutterSequenceCallback {
void onShutterSequence(com.sony.scalar.hardware.CameraSequence.RawData a0, com.sony.scalar.hardware.CameraSequence a1);
}
}
