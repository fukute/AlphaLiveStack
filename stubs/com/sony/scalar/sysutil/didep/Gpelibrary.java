package com.sony.scalar.sysutil.didep;
public class Gpelibrary {
public static final int ACTIVITY_STATE_CREATE = 0;
public static final int ACTIVITY_STATE_DESTROY = 6;
public static final int ACTIVITY_STATE_PAUSE = 4;
public static final int ACTIVITY_STATE_RESTART = 2;
public static final int ACTIVITY_STATE_RESUME = 3;
public static final int ACTIVITY_STATE_START = 1;
public static final int ACTIVITY_STATE_STOP = 5;
public static void changeFrameBufferPixel(com.sony.scalar.sysutil.didep.Gpelibrary.GS_FRAMEBUFFER_TYPE a0) { throw new RuntimeException(); }
public static void onActivityStateChanged(int a0, int a1) { throw new RuntimeException(); }
public static void onWindowFocusChanged(boolean a0, int a1) { throw new RuntimeException(); }
public static void updateEnable(com.sony.scalar.sysutil.didep.Gpelibrary.GS_SWITCH_TYPE a0) { throw new RuntimeException(); }
public static class GS_FRAMEBUFFER_TYPE {
public static final com.sony.scalar.sysutil.didep.Gpelibrary.GS_FRAMEBUFFER_TYPE ABGR8888 = null;
public static final com.sony.scalar.sysutil.didep.Gpelibrary.GS_FRAMEBUFFER_TYPE RGBA4444 = null;
public static com.sony.scalar.sysutil.didep.Gpelibrary.GS_FRAMEBUFFER_TYPE valueOf(java.lang.String a0) { throw new RuntimeException(); }
public static com.sony.scalar.sysutil.didep.Gpelibrary.GS_FRAMEBUFFER_TYPE[] values() { throw new RuntimeException(); }
}
public static class GS_SWITCH_TYPE {
public static final com.sony.scalar.sysutil.didep.Gpelibrary.GS_SWITCH_TYPE SWITCH_CANCEL = null;
public static final com.sony.scalar.sysutil.didep.Gpelibrary.GS_SWITCH_TYPE SWITCH_OFF = null;
public static final com.sony.scalar.sysutil.didep.Gpelibrary.GS_SWITCH_TYPE SWITCH_ON = null;
public static com.sony.scalar.sysutil.didep.Gpelibrary.GS_SWITCH_TYPE valueOf(java.lang.String a0) { throw new RuntimeException(); }
public static com.sony.scalar.sysutil.didep.Gpelibrary.GS_SWITCH_TYPE[] values() { throw new RuntimeException(); }
}
}
