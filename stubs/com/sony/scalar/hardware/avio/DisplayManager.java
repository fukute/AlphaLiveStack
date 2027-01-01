package com.sony.scalar.hardware.avio;
public class DisplayManager {
public static final int ASPECT_RATIO_11_9 = 5;
public static final int ASPECT_RATIO_16_9 = 2;
public static final int ASPECT_RATIO_3_2 = 1;
public static final int ASPECT_RATIO_4_3 = 3;
public static final int ASPECT_RATIO_5_3 = 4;
public static final int ASPECT_RATIO_UNDEFINED = 0;
public static final int BURN_IN_OLED_ARISE = 1;
public static final int BURN_IN_OLED_CLEAR = 0;
public static final java.lang.String DEVICE_ID_FINDER = "DEVICE_ID_FINDER";
public static final java.lang.String DEVICE_ID_HDMI = "DEVICE_ID_HDMI";
public static final java.lang.String DEVICE_ID_NONE = "DEVICE_ID_NONE";
public static final java.lang.String DEVICE_ID_PANEL = "DEVICE_ID_PANEL";
public static final java.lang.String DEVICE_ID_SETTING_RELEASE = "DEVICE_ID_SETTING_RELEASE";
public static final int EVENT_ATTACH_DEVICE = 8192;
public static final int EVENT_CHANGE_VIEW_PATTERN = 16384;
public static final int EVENT_DETACH_DEVICE = 8448;
public static final int EVENT_HDMI_FORMAT = 12288;
public static final int EVENT_START_QFHD_FORMAT_OUTPUT = 24576;
public static final int EVENT_STOP_QFHD_FORMAT_OUTPUT = 24832;
public static final int EVENT_SWITCH_DEVICE = 4096;
public static final int HDMI_FMT_D1 = 1;
public static final int HDMI_FMT_D2 = 2;
public static final int HDMI_FMT_D3 = 3;
public static final int HDMI_FMT_D4 = 4;
public static final int HDMI_FMT_D5 = 5;
public static final int HDMI_FMT_INVALID = 0;
public static final int HDMI_FMT_QFHD = 6;
public static final java.lang.String OSD_OUTPUT_OFF = "OSD_OUTPUT_OFF";
public static final java.lang.String OSD_OUTPUT_ON = "OSD_OUTPUT_ON";
public static final java.lang.String SAVING_BATTERY_OFF = "SAVING_BATTERY_OFF";
public static final java.lang.String SAVING_BATTERY_ON = "SAVING_BATTERY_ON";
public static final java.lang.String SCREEN_GAIN_CONTROL_LUMINANCE_ALPHA = "SCREEN_GAIN_CONTROL_LUMINANCE_ALPHA";
public static final java.lang.String SCREEN_GAIN_CONTROL_LUMINANCE_ONLY = "SCREEN_GAIN_CONTROL_LUMINANCE_ONLY";
public static final java.lang.String SCREEN_GAIN_NO_CONTROL = "SCREEN_GAIN_NO_CONTROL";
public static final int SIGNAL_INVALID = -1;
public static final int SIGNAL_NTSC = 0;
public static final int SIGNAL_PAL = 1;
public static final int TCUB_DISPLAY_SELECT_TC = 0;
public static final int TCUB_DISPLAY_SELECT_UB = 1;
public static final int TCUB_GRAPHIC_OUTPUT_0 = 1;
public static final int TCUB_GRAPHIC_OUTPUT_1 = 2;
public static final int TCUB_GRAPHIC_OUTPUT_2 = 4;
public static final int TCUB_GRAPHIC_OUTPUT_ALL = 7;
public static final int TCUB_GRAPHIC_OUTPUT_EVF = 2;
public static final int TCUB_GRAPHIC_OUTPUT_LINEOUT = 4;
public static final int TCUB_GRAPHIC_OUTPUT_PANEL = 1;
public static final int VIEW_PATTERN_180 = 2;
public static final int VIEW_PATTERN_INVALID = -1;
public static final int VIEW_PATTERN_NORMAL = 0;
public static final int VIEW_PATTERN_NORMAL_OSD180 = 5;
public static final int VIEW_PATTERN_OSD_NORMAL = 4;
public static final int VIEW_PATTERN_REVERSE = 3;
public static final int VIEW_PATTERN_REVERSE_OSD180 = 1;
public DisplayManager() {}
public  void controlGraphicsOutputAll(boolean a0) { throw new RuntimeException(); }
public  void finish() { throw new RuntimeException(); }
public  java.lang.String getActiveDevice() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.avio.DisplayManager.DeviceStatus getActiveDeviceStatus() { throw new RuntimeException(); }
public  java.lang.String[] getActiveDevices() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.avio.DisplayManager.DeviceStatus[] getAllDevicesStatus() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.avio.DisplayManager.DeviceInfo getDeviceInfo(java.lang.String a0) { throw new RuntimeException(); }
public  com.sony.scalar.hardware.avio.DisplayManager.VideoRect getDisplayedVideoRect() { throw new RuntimeException(); }
public  java.lang.String getSavingBatteryMode() { throw new RuntimeException(); }
public  java.lang.String getScreenGainControlType() { throw new RuntimeException(); }
public  java.util.List getSupportedScreenGainControlTypes() { throw new RuntimeException(); }
public  java.util.List getSupportedTcUbOutput() { throw new RuntimeException(); }
public  int getTcUbOutput() { throw new RuntimeException(); }
public  void invisibleTcUb() { throw new RuntimeException(); }
public  void releaseDisplayStatusListener() { throw new RuntimeException(); }
public  void releaseLayoutStatusListener() { throw new RuntimeException(); }
public  void releaseOnScreenDisplayListener() { throw new RuntimeException(); }
public  void releaseOrientationRollListener() { throw new RuntimeException(); }
public  void setDisplayStatusListener(com.sony.scalar.hardware.avio.DisplayManager.DisplayEventListener a0) { throw new RuntimeException(); }
public  void setLayoutStatusListener(com.sony.scalar.hardware.avio.DisplayManager.VideoLayoutStatusListener a0) { throw new RuntimeException(); }
public  void setOSDOutput(java.lang.String a0, java.lang.String a1) { throw new RuntimeException(); }
public  void setOnScreenDisplayListener(com.sony.scalar.hardware.avio.DisplayManager.OnScreenDisplayListener a0) { throw new RuntimeException(); }
public  void setOrientationRollListener(com.sony.scalar.hardware.avio.DisplayManager.OrientationRollListener a0) { throw new RuntimeException(); }
public  void setSavingBatteryMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setScreenGainControlType(java.lang.String a0) { throw new RuntimeException(); }
public  void setTcUbOutput(int a0) { throw new RuntimeException(); }
public  void startQfhdFormatOutput() { throw new RuntimeException(); }
public  void stopQfhdFormatOutput() { throw new RuntimeException(); }
public  void switchDisplayOutputTo(java.lang.String a0) { throw new RuntimeException(); }
public  void visibleTcUb(android.graphics.Point a0) { throw new RuntimeException(); }
public  void visibleTcUb(android.graphics.Point a0, int a1) { throw new RuntimeException(); }
public static class VideoRect {
public int pxBottom;
public int pxLeft;
public int pxRight;
public int pxTop;
}
public static interface VideoLayoutStatusListener {
void onLayoutChanged(com.sony.scalar.hardware.avio.DisplayManager.VideoRect a0);
}
public static interface OrientationRollListener {
void onChanged(int a0);
}
public static class DeviceStatus {
public static final boolean OFF = false;
public static final boolean ON = false;
public boolean active;
public int format;
public java.lang.String id;
public int ntpal;
public boolean qfhdFormatSupported;
public int viewPattern;
}
public static class DeviceInfo {
public int aspect;
public int res_h;
public int res_w;
}
public static interface DisplayEventListener {
void onDeviceStatusChanged(int a0);
}
public static interface OnScreenDisplayListener {
void onPreventBurnInOLED(int a0);
}
}
