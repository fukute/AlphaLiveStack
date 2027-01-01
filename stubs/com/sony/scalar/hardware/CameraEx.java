package com.sony.scalar.hardware;
public class CameraEx {
public static final int FOCUS_DRIVE_DIRECTION_FAR = 1;
public static final int FOCUS_DRIVE_DIRECTION_NEAR = 0;
public static final int MOVIE_MODE_MULTI_STREAMING = 1;
public static final int MOVIE_MODE_SINGLE = 0;
public static final int PREVIEW_ASPECT_TYPE_16_9 = 1;
public static final int PREVIEW_ASPECT_TYPE_3_2 = 0;
public static final int PROGRAM_LINE_RESET = 0;
public static final int RECORDING_MODE_MOVIE = 1;
public static final int RECORDING_MODE_MULTI_MOVIE = 1;
public static final int RECORDING_MODE_MULTI_MOVIE_2 = 2;
public static final int RECORDING_MODE_STILL = 0;
public static final int ZOOM_DIRECTION_TELE = 0;
public static final int ZOOM_DIRECTION_WIDE = 1;
public static com.sony.scalar.hardware.CameraEx open(int a0, com.sony.scalar.hardware.CameraEx.OpenOptions a1) { throw new RuntimeException(); }
public  void adjustAperture(int a0) { throw new RuntimeException(); }
public  void adjustProgramLine(int a0) { throw new RuntimeException(); }
public  void adjustShutterSpeed(int a0) { throw new RuntimeException(); }
public  void burstableTakePicture() { throw new RuntimeException(); }
public  void cancelExposure() { throw new RuntimeException(); }
public  boolean cancelSelfTimerShutter() { throw new RuntimeException(); }
public  void cancelTakePicture() { throw new RuntimeException(); }
public  void captureCustomWhiteBalance(com.sony.scalar.hardware.CameraEx.CustomWhiteBalanceCallback a0) { throw new RuntimeException(); }
public  void captureCustomWhiteBalance(com.sony.scalar.hardware.CameraEx.CustomWhiteBalanceCallback a0, boolean a1) { throw new RuntimeException(); }
public  android.hardware.Camera.Parameters createEmptyParameters() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.GammaTable createGammaTable() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.GammaTable createGammmaTable() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.ParametersModifier createParametersModifier(android.hardware.Camera.Parameters a0) { throw new RuntimeException(); }
public  void decrementAperture() { throw new RuntimeException(); }
public  void decrementShutterSpeed() { throw new RuntimeException(); }
public  void disableIrisRing() { throw new RuntimeException(); }
public  void disableSettingChangedTypes(int[] a0) { throw new RuntimeException(); }
public  void enableIrisRing() { throw new RuntimeException(); }
public  void enableSettingChangedTypes(int[] a0) { throw new RuntimeException(); }
public  void executeAutoFocusStartTrigger(boolean a0, java.lang.String a1) { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.SelectedColor getChannelColorSelect(int a0) { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.GammaTable getExtendedGammaTable() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.GammaTable getExtendedGammmaTable() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.ExternalFlashInfo getExternalFlashInfo() { throw new RuntimeException(); }
public  boolean getFlashStatus() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.FocusAreaInfos[] getFocusAreaInfos(int a0) { throw new RuntimeException(); }
public  int getInhibitionInfo() { throw new RuntimeException(); }
public  android.hardware.Camera.Parameters getInitialParameters() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.LensInfo getLensInfo() { throw new RuntimeException(); }
public  android.hardware.Camera getNormalCamera() { throw new RuntimeException(); }
public  com.sony.scalar.hardware.CameraEx.SelectedColor getPreviewDisplayColor(int a0, int a1) { throw new RuntimeException(); }
public  int getPreviewMagnificationRatio(int a0) { throw new RuntimeException(); }
public  void getProperExposureLevel() { throw new RuntimeException(); }
public  android.hardware.Camera.Parameters getSupportedParameters() { throw new RuntimeException(); }
public  android.hardware.Camera.Parameters getSupportedParameters(int a0) { throw new RuntimeException(); }
public  boolean hasSupportedParameters() { throw new RuntimeException(); }
public  void incrementAperture() { throw new RuntimeException(); }
public  void incrementShutterSpeed() { throw new RuntimeException(); }
public  void release() { throw new RuntimeException(); }
public  void reopen(com.sony.scalar.hardware.CameraEx.OpenOptions a0, com.sony.scalar.hardware.CameraEx.OpenCallback a1) { throw new RuntimeException(); }
public  void resetDigitalZoom() { throw new RuntimeException(); }
public  void resetQuickAutoFocus(java.lang.String a0) { throw new RuntimeException(); }
public  void saveCustomWhiteBalance(int a0) { throw new RuntimeException(); }
public final void setAdditionalDataSize(int a0, int a1, boolean a2, com.sony.scalar.hardware.CameraEx.AdditionalDataSizeSetCallback a3) { throw new RuntimeException(); }
public final void setApertureChangeListener(com.sony.scalar.hardware.CameraEx.ApertureChangeListener a0) { throw new RuntimeException(); }
public final void setApertureStfFNumberListener(com.sony.scalar.hardware.CameraEx.ApertureStfFNumberListener a0) { throw new RuntimeException(); }
public final void setAutoApscModeListener(com.sony.scalar.hardware.CameraEx.AutoApscModeListener a0) { throw new RuntimeException(); }
public final void setAutoCameraGainListener(com.sony.scalar.hardware.CameraEx.AutoCameraGainListener a0) { throw new RuntimeException(); }
public  void setAutoFocusDoneListener(com.sony.scalar.hardware.CameraEx.AutoFocusDoneListener a0) { throw new RuntimeException(); }
public  void setAutoFocusStartListener(com.sony.scalar.hardware.CameraEx.AutoFocusStartListener a0) { throw new RuntimeException(); }
public final void setAutoISOSensitivityListener(com.sony.scalar.hardware.CameraEx.AutoISOSensitivityListener a0) { throw new RuntimeException(); }
public  void setAutoPictureReviewControl(com.sony.scalar.hardware.CameraEx.AutoPictureReviewControl a0) { throw new RuntimeException(); }
public  void setAutoPreviewMagnification() { throw new RuntimeException(); }
public final void setAutoSceneModeListener(com.sony.scalar.hardware.CameraEx.AutoSceneModeListener a0) { throw new RuntimeException(); }
public  void setCaptureStatusListener(com.sony.scalar.hardware.CameraEx.OnCaptureStatusListener a0) { throw new RuntimeException(); }
public  void setColorSelectToChannel(int a0, com.sony.scalar.hardware.CameraEx.SelectedColor a1) { throw new RuntimeException(); }
public  void setDigitalZoom(int a0) { throw new RuntimeException(); }
public final void setEquipmentCallback(com.sony.scalar.hardware.CameraEx.EquipmentCallback a0) { throw new RuntimeException(); }
public final void setErrorCallback(com.sony.scalar.hardware.CameraEx.ErrorCallback a0) { throw new RuntimeException(); }
public  void setExifInfo(com.sony.scalar.hardware.CameraEx.ExifInfo a0) { throw new RuntimeException(); }
public final void setExposureCompleteListener(com.sony.scalar.hardware.CameraEx.ExposureCompleteListener a0) { throw new RuntimeException(); }
public  void setExtendedGammaTable(com.sony.scalar.hardware.CameraEx.GammaTable a0) { throw new RuntimeException(); }
public  void setExtendedGammmaTable(com.sony.scalar.hardware.CameraEx.GammaTable a0) { throw new RuntimeException(); }
public final void setFaceDetectionListener(com.sony.scalar.hardware.CameraEx.FaceDetectionListener a0) { throw new RuntimeException(); }
public  void setFlashChargingStateListener(com.sony.scalar.hardware.CameraEx.FlashChargingStateListener a0) { throw new RuntimeException(); }
public  void setFlashEmittingListener(com.sony.scalar.hardware.CameraEx.FlashEmittingListener a0) { throw new RuntimeException(); }
public  void setFocalLengthChangeListener(com.sony.scalar.hardware.CameraEx.FocalLengthChangeListener a0) { throw new RuntimeException(); }
public final void setFocusAreaListener(com.sony.scalar.hardware.CameraEx.FocusAreaListener a0) { throw new RuntimeException(); }
public final void setFocusDriveListener(com.sony.scalar.hardware.CameraEx.FocusDriveListener a0) { throw new RuntimeException(); }
public  void setFocusLightStateListener(com.sony.scalar.hardware.CameraEx.FocusLightStateListener a0) { throw new RuntimeException(); }
public  void setForceExposureLevel(int a0) { throw new RuntimeException(); }
public final void setIntervalRecListener(com.sony.scalar.hardware.CameraEx.IntervalRecListener a0) { throw new RuntimeException(); }
public  void setIntervalRecMode(boolean a0) { throw new RuntimeException(); }
public  void setJpegListener(com.sony.scalar.hardware.CameraEx.JpegListener a0) { throw new RuntimeException(); }
public final void setMeteringModeInfoListener(com.sony.scalar.hardware.CameraEx.MeteringModeInfoListener a0) { throw new RuntimeException(); }
public final void setMotionRecognitionListener(com.sony.scalar.hardware.CameraEx.MotionRecognitionListener a0) { throw new RuntimeException(); }
public final void setMotionShotResultListener(com.sony.scalar.hardware.CameraEx.MotionShotResultListener a0) { throw new RuntimeException(); }
public final void setNDFilterListener(com.sony.scalar.hardware.CameraEx.NDFilterStatusListener a0) { throw new RuntimeException(); }
public final void setPowerZoomListener(com.sony.scalar.hardware.CameraEx.PowerZoomListener a0) { throw new RuntimeException(); }
public  void setPreviewAnalizeListener(com.sony.scalar.hardware.CameraEx.PreviewAnalizeListener a0) { throw new RuntimeException(); }
public  void setPreviewMagnification(int a0, android.util.Pair a1) { throw new RuntimeException(); }
public  void setPreviewMagnificationListener(com.sony.scalar.hardware.CameraEx.PreviewMagnificationListener a0) { throw new RuntimeException(); }
public  void setPreviewStartListener(com.sony.scalar.hardware.CameraEx.PreviewStartListener a0) { throw new RuntimeException(); }
public final void setProgramLineListener(com.sony.scalar.hardware.CameraEx.ProgramLineListener a0) { throw new RuntimeException(); }
public  void setProgramLineRangeOverListener(com.sony.scalar.hardware.CameraEx.ProgramLineRangeOverListener a0) { throw new RuntimeException(); }
public  void setProperExposureLevelCallback(com.sony.scalar.hardware.CameraEx.ProperExposureLevelCallback a0) { throw new RuntimeException(); }
public  void setQuickAutoFocus(java.lang.String a0) { throw new RuntimeException(); }
public  void setRecordingMedia(java.lang.String a0, com.sony.scalar.hardware.CameraEx.RecordingMediaChangeCallback a1) { throw new RuntimeException(); }
public  void setSceneRecognitionJudgeListener(com.sony.scalar.hardware.CameraEx.SceneRecognitionJudgeListener a0) { throw new RuntimeException(); }
public  void setSettingChangedListener(com.sony.scalar.hardware.CameraEx.SettingChangedListener a0) { throw new RuntimeException(); }
public  void setShutterListener(com.sony.scalar.hardware.CameraEx.ShutterListener a0) { throw new RuntimeException(); }
public final void setShutterSpeedChangeListener(com.sony.scalar.hardware.CameraEx.ShutterSpeedChangeListener a0) { throw new RuntimeException(); }
public final void setSteadyRecognitionListener(com.sony.scalar.hardware.CameraEx.SteadyRecognitionListener a0) { throw new RuntimeException(); }
public final void setStoreImageCompleteListener(com.sony.scalar.hardware.CameraEx.StoreImageCompleteListener a0) { throw new RuntimeException(); }
public  void setToggleFocusMode(boolean a0) { throw new RuntimeException(); }
public final void setTrackingFocusListener(com.sony.scalar.hardware.CameraEx.TrackingFocusListener a0) { throw new RuntimeException(); }
public final void setZoomChangeListener(com.sony.scalar.hardware.CameraEx.ZoomChangeListener a0) { throw new RuntimeException(); }
public  boolean shiftFocusPosition(int a0) { throw new RuntimeException(); }
public  void startAutoZoom() { throw new RuntimeException(); }
public  void startCustomWhiteBalanceCapture() { throw new RuntimeException(); }
public  void startDirectShutter() { throw new RuntimeException(); }
public  void startFaceDetection(int a0) { throw new RuntimeException(); }
public  void startFocusHold() { throw new RuntimeException(); }
public  void startIntervalRec() { throw new RuntimeException(); }
public  void startOneShotFocusDrive(int a0, int a1) { throw new RuntimeException(); }
public  void startSelfTimerShutter() { throw new RuntimeException(); }
public  void startTrackingFocus(int a0, int a1) { throw new RuntimeException(); }
public  void startZoom(int a0, int a1) { throw new RuntimeException(); }
public  void stopAutoZoom() { throw new RuntimeException(); }
public  void stopCustomWhiteBalanceCapture() { throw new RuntimeException(); }
public  void stopDirectShutter(com.sony.scalar.hardware.CameraEx.DirectShutterStoppedCallback a0) { throw new RuntimeException(); }
public  void stopFaceDetection() { throw new RuntimeException(); }
public  void stopFocusHold() { throw new RuntimeException(); }
public  void stopIntervalRec() { throw new RuntimeException(); }
public  void stopPreviewMagnification() { throw new RuntimeException(); }
public  void stopTrackingFocus() { throw new RuntimeException(); }
public  void stopZoom() { throw new RuntimeException(); }
public  void withSupportedParameters(boolean a0) { throw new RuntimeException(); }
public static class GammaTable extends com.sony.scalar.hardware.DeviceBuffer {
public  boolean isPictureEffectGammaForceOff() { throw new RuntimeException(); }
public  void setPictureEffectGammaForceOff(boolean a0) { throw new RuntimeException(); }
}
public static interface FaceDetectionListener {

}
public static interface DirectShutterStoppedCallback {
void onShutterStopped(com.sony.scalar.hardware.CameraEx a0);
}
public static class SelectedColor {
public int Cb;
public int Cr;
public int Phase;
public int Range;
public int Saturation;
public int Y;
public SelectedColor() {}
}
public static class ExifInfo {
public int fNumberDenom;
public int fNumberMinDenom;
public int fNumberMinNumer;
public int fNumberNumer;
public int focalLengthDenom;
public int focalLengthNumer;
public java.lang.String lensName;
public boolean writeMode;
public ExifInfo() {}
}
public static interface NDFilterStatusListener {
void onChanged(boolean a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface ShutterListener {
public static final int STATUS_CANCELED = 1;
public static final int STATUS_ERROR = 2;
public static final int STATUS_OK = 0;
void onShutter(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static class OpenOptions {
public OpenOptions() {}
public  void setInheritSetting(boolean a0) { throw new RuntimeException(); }
public  void setMovieMode(int a0) { throw new RuntimeException(); }
public  void setPreview(boolean a0) { throw new RuntimeException(); }
public  void setRecordingMode(int a0) { throw new RuntimeException(); }
public  void setTargetMedia(java.lang.String a0) { throw new RuntimeException(); }
}
public static interface CustomWhiteBalanceCallback {
void onCapture(com.sony.scalar.hardware.CameraEx.CustomWhiteBalanceInfo a0, com.sony.scalar.hardware.CameraEx a1);
}
public static class ApertureInfo {
public int currentAperture;
public int currentAvailableMax;
public int currentAvailableMin;
public ApertureInfo() {}
}
public static interface IntervalRecListener {
void onStart(boolean a0, com.sony.scalar.hardware.CameraEx a1);
void onStop(com.sony.scalar.hardware.CameraEx a0);
}
public static interface ProgramLineListener {
void onChanged(boolean a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface PictureReviewInfoListener {
void onGetInfo(com.sony.scalar.hardware.CameraEx.ReviewInfo a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface PreviewAnalizeListener {
void onAnalizedData(com.sony.scalar.hardware.CameraEx.AnalizedData a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface ProperExposureLevelCallback {
void onControlLevelNotify(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface FocusAreaListener {
void onChanged(com.sony.scalar.hardware.CameraEx.FocusAreaInfos a0, com.sony.scalar.hardware.CameraEx a1);
}
public static class FocusAreaRectInfo {
public boolean enable;
public int index;
public android.graphics.Rect rect;
public FocusAreaRectInfo() {}
}
public static interface FlashChargingStateListener {
public static final int CHARGE_DONE = 0;
public static final int CHARGE_ERROR = 2;
public static final int CHARGE_ING = 1;
void onChanged(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface SceneRecognitionJudgeListener {
void onChanged(java.lang.String a0, java.lang.String a1, com.sony.scalar.hardware.CameraEx a2);
}
public static class PrvwMagInfo {
public int magInfoFocusPos;
public boolean magInfoFocusRing;
public PrvwMagInfo() {}
}
public static class MeteringModeInfo {
public int spotX;
public int spotY;
public MeteringModeInfo() {}
}
public static interface AdditionalDataSizeSetCallback {
void onSetComplete(com.sony.scalar.hardware.CameraEx a0);
}
public static class ParametersModifier {
public static final java.lang.String AE_LOCK_OFF = "unlocked";
public static final java.lang.String AE_LOCK_ON = "locked";
public static final java.lang.String AE_LOCK_SPOT = "spot";
public static final java.lang.String ANGLE_120 = "angle_120";
public static final java.lang.String ANGLE_170 = "angle_170";
public static final java.lang.String ANGLE_MIDDLE = "angle_middle";
public static final java.lang.String ANGLE_NARROW = "angle_narrow";
public static final java.lang.String ANGLE_WIDE = "angle_wide";
public static final java.lang.String ANTI_HAND_BLUR_INFO_FROM_LENS = "from-lens";
public static final java.lang.String ANTI_HAND_BLUR_INFO_MANUAL = "manual";
public static final java.lang.String ANTI_HAND_BLUR_MODE_CONTINUOUS = "keep";
public static final java.lang.String ANTI_HAND_BLUR_MODE_OFF = "off";
public static final java.lang.String ANTI_HAND_BLUR_MODE_SHOOT = "onetime";
public static final java.lang.String APERTURE_STF_LEVEL_HI = "hi";
public static final java.lang.String APERTURE_STF_LEVEL_LOW = "low";
public static final java.lang.String APERTURE_STF_LEVEL_MID = "mid";
public static final java.lang.String APERTURE_STF_LEVEL_OFF = "off";
public static final java.lang.String APERTURE_STF_MODE_OFF = "off";
public static final java.lang.String APERTURE_STF_MODE_ON = "on";
public static final java.lang.String APSC_MODE_AUTO = "auto";
public static final java.lang.String APSC_MODE_OFF = "off";
public static final java.lang.String APSC_MODE_ON = "on";
public static final java.lang.String AUTO_FOCUS_MODE_AF_A = "af-a";
public static final java.lang.String AUTO_FOCUS_MODE_AF_C = "af-c";
public static final java.lang.String AUTO_FOCUS_MODE_AF_S = "af-s";
public static final java.lang.String AUTO_FOCUS_MODE_MOVIE = "movie";
public static final java.lang.String BOL_BURST_DRIVE_SPEED_HIGH = "high";
public static final java.lang.String BOL_BURST_DRIVE_SPEED_LOW = "low";
public static final java.lang.String BOL_BURST_DRIVE_SPEED_MIDDLE = "middle";
public static final java.lang.String BRACKET_MODE_COLOR = "color";
public static final java.lang.String BRACKET_MODE_DRO = "dro";
public static final java.lang.String BRACKET_MODE_EXPOSURE = "exposure";
public static final java.lang.String BRACKET_MODE_WHITE_BALANCE = "white-balance";
public static final java.lang.String BRACKET_ORDER_START_MINUS = "start-minus";
public static final java.lang.String BRACKET_ORDER_START_ZERO = "start-zero";
public static final java.lang.String BRACKET_STEP_PERIOD_HIGH = "high";
public static final java.lang.String BRACKET_STEP_PERIOD_LOW = "low";
public static final java.lang.String BURST_DRIVE_BUTTON_RELEASE_BEHAVE_CONTINUE = "continue";
public static final java.lang.String BURST_DRIVE_BUTTON_RELEASE_BEHAVE_STOP = "stop";
public static final java.lang.String BURST_DRIVE_SPEED_HIGH = "high";
public static final java.lang.String BURST_DRIVE_SPEED_LOW = "low";
public static final java.lang.String BURST_DRIVE_SPEED_MIDDLE = "middle";
public static final int CAMERA_GAIN_AUTO = -2147483648;
public static final java.lang.String CINEMA_TONE_1 = "on-1";
public static final java.lang.String CINEMA_TONE_2 = "on-2";
public static final java.lang.String CINEMA_TONE_OFF = "off";
public static final java.lang.String COLOR_DEPTH_TYPE_BLUE = "blue";
public static final java.lang.String COLOR_DEPTH_TYPE_CYAN = "cyan";
public static final java.lang.String COLOR_DEPTH_TYPE_GREEN = "green";
public static final java.lang.String COLOR_DEPTH_TYPE_MAGENTA = "magenta";
public static final java.lang.String COLOR_DEPTH_TYPE_RED = "red";
public static final java.lang.String COLOR_DEPTH_TYPE_YELLOW = "yellow";
public static final java.lang.String COLOR_MODE_CLEAR = "clear";
public static final java.lang.String COLOR_MODE_DEEP = "deep";
public static final java.lang.String COLOR_MODE_LANDSCAPE = "landscape";
public static final java.lang.String COLOR_MODE_LIGHT = "light";
public static final java.lang.String COLOR_MODE_MONO = "mono";
public static final java.lang.String COLOR_MODE_NEUTRAL = "neutral";
public static final java.lang.String COLOR_MODE_NIGHT = "night";
public static final java.lang.String COLOR_MODE_PORTRAIT = "portrait";
public static final java.lang.String COLOR_MODE_REAL = "real";
public static final java.lang.String COLOR_MODE_RED_LEAVES = "red-leaves";
public static final java.lang.String COLOR_MODE_SEPIA = "sepia";
public static final java.lang.String COLOR_MODE_STANDARD = "standard";
public static final java.lang.String COLOR_MODE_SUNSET = "sunset";
public static final java.lang.String COLOR_MODE_VIVID = "vivid";
public static final java.lang.String COLOR_SELECT_MODE_EXTRACT = "extract";
public static final java.lang.String COLOR_SELECT_MODE_OFF = "off";
public static final java.lang.String COLOR_SELECT_MODE_REVISION = "revision";
public static final java.lang.String COLOR_SPACE_EXPANDED = "expanded";
public static final java.lang.String COLOR_SPACE_STANDARD = "standard";
public static final java.lang.String DIGITAL_ZOOM_TYPE_PRECISION = "precision";
public static final java.lang.String DIGITAL_ZOOM_TYPE_SMART = "smart";
public static final java.lang.String DIGITAL_ZOOM_TYPE_SUPER_RESOLUTION = "super-resolution";
public static final java.lang.String DRIVE_MODE_BOL_BURST = "bol_burst";
public static final java.lang.String DRIVE_MODE_BRACKET = "bracket";
public static final java.lang.String DRIVE_MODE_BURST = "burst";
public static final java.lang.String DRIVE_MODE_SINGLE = "single";
public static final java.lang.String DRIVE_MODE_SPEED_PRIOR_BURST = "speed-prior-burst";
public static final java.lang.String DRO_MODE_AUTO = "auto";
public static final java.lang.String DRO_MODE_OFF = "off";
public static final java.lang.String DRO_MODE_ON = "on";
public static final java.lang.String EXPOSURE_BRACKET_MODE_CONTINUE = "continue";
public static final java.lang.String EXPOSURE_BRACKET_MODE_SINGLE = "single";
public static final java.lang.String FACE_DETECTION_MODE_ADULT = "adult";
public static final java.lang.String FACE_DETECTION_MODE_AUTO = "auto";
public static final java.lang.String FACE_DETECTION_MODE_CHILD = "child";
public static final java.lang.String FACE_DETECTION_MODE_OFF = "off";
public static final java.lang.String FLASH_TYPE_FRONT_SYNC = "front-sync";
public static final java.lang.String FLASH_TYPE_REAR_SYNC = "rear-sync";
public static final java.lang.String FLASH_TYPE_SLOW_REAR_SYNC = "slow-rear-sync";
public static final java.lang.String FLASH_TYPE_SLOW_SYNC = "slow-sync";
public static final java.lang.String FLASH_TYPE_WIRELESS = "wireless";
public static final java.lang.String FLEXIBLE_SPOT_SIZE_L = "large";
public static final java.lang.String FLEXIBLE_SPOT_SIZE_M = "midium";
public static final java.lang.String FLEXIBLE_SPOT_SIZE_S = "small";
public static final java.lang.String FLIP_IMAGE_LEFT_RIGHT = "flip-left-right";
public static final java.lang.String FLIP_IMAGE_UP_DOWN = "flip-up-down";
public static final java.lang.String FOCUS_AREA_MODE_CENTER = "center";
public static final java.lang.String FOCUS_AREA_MODE_CENTER_SPOT = "center-spot";
public static final java.lang.String FOCUS_AREA_MODE_FLEX_SPOT = "flex-spot";
public static final java.lang.String FOCUS_AREA_MODE_LOCAL = "local";
public static final java.lang.String FOCUS_AREA_MODE_MINIATURE = "miniature";
public static final java.lang.String FOCUS_AREA_MODE_MULTI = "multi";
public static final java.lang.String FOCUS_AREA_MODE_SEMIWIDE = "semiwide";
public static final java.lang.String FOCUS_AREA_MODE_SEMI_MULTI = "semi-multi";
public static final java.lang.String FOCUS_AREA_MODE_SPOT = "spot";
public static final java.lang.String FOCUS_AREA_MODE_TOUCH = "touch";
public static final java.lang.String FOCUS_AREA_MODE_TRACKING = "tracking";
public static final java.lang.String FOCUS_AREA_MODE_WIDE = "wide";
public static final java.lang.String FOCUS_MODE_DMF = "dmf";
public static final java.lang.String FOCUS_MODE_MANUAL = "manual";
public static final java.lang.String FOCUS_MODE_NEIGHBOR = "neighbor";
public static final java.lang.String HDR_MODE_AUTO = "auto";
public static final java.lang.String HDR_MODE_OFF = "off";
public static final java.lang.String HDR_MODE_ON = "on";
public static final java.lang.String IMAGE_ASPECT_RATIO_16_9 = "16:9";
public static final java.lang.String IMAGE_ASPECT_RATIO_1_1 = "1:1";
public static final java.lang.String IMAGE_ASPECT_RATIO_3_2 = "3:2";
public static final java.lang.String IMAGE_ASPECT_RATIO_4_3 = "4:3";
public static final java.lang.String IMAGE_SIZE_L = "large";
public static final java.lang.String IMAGE_SIZE_M = "midium";
public static final java.lang.String IMAGE_SIZE_S = "small";
public static final java.lang.String IMAGE_SIZE_VGA = "vga";
public static final java.lang.String ISO_AUTO_MIN_SHUT_SPEED_MODE_AUTO = "auto";
public static final java.lang.String ISO_AUTO_MIN_SHUT_SPEED_MODE_FAST1 = "fast1";
public static final java.lang.String ISO_AUTO_MIN_SHUT_SPEED_MODE_FAST2 = "fast2";
public static final java.lang.String ISO_AUTO_MIN_SHUT_SPEED_MODE_MANUAL = "manual";
public static final java.lang.String ISO_AUTO_MIN_SHUT_SPEED_MODE_SLOW1 = "slow1";
public static final java.lang.String ISO_AUTO_MIN_SHUT_SPEED_MODE_SLOW2 = "slow2";
public static final java.lang.String LENS_CORRECTION_CHROMA_BLUE = "chroma-b";
public static final java.lang.String LENS_CORRECTION_CHROMA_RED = "chroma-r";
public static final java.lang.String LENS_CORRECTION_DISTOTION = "distotion";
public static final java.lang.String LENS_CORRECTION_DISTOTION_MIDDLE = "distotion-m";
public static final java.lang.String LENS_CORRECTION_SHADING_COLOR_BLUE = "shading-cb";
public static final java.lang.String LENS_CORRECTION_SHADING_COLOR_MIDDLE = "shading-cm";
public static final java.lang.String LENS_CORRECTION_SHADING_COLOR_RED = "shading-cr";
public static final java.lang.String LENS_CORRECTION_SHADING_WHOLE = "shading-w";
public static final java.lang.String LENS_CORRECTION_SHADING_WHOLE_MIDDLE = "shading-wm";
public static final java.lang.String METERING_MODE_CENTER_SPOT = "center-spot";
public static final java.lang.String METERING_MODE_CENTER_WEIGHTED = "center-weighted";
public static final java.lang.String METERING_MODE_CENTER_WEIGHTED_AVERAGE = "center-weighted-average";
public static final java.lang.String METERING_MODE_ENTIRE_SCREEN_AVERAGE = "entire-screen-average";
public static final java.lang.String METERING_MODE_HIGHLIGHT_WEIGHTED = "highlight-weighted";
public static final java.lang.String METERING_MODE_MULTI = "multi";
public static final java.lang.String METERING_MODE_POINT_CENTER = "center";
public static final java.lang.String METERING_MODE_POINT_FOCUS_POSITION_LINK = "focus-position-link";
public static final java.lang.String METERING_MODE_SPOT_SIZE_3X = "3x";
public static final java.lang.String METERING_MODE_SPOT_SIZE_NONE = "none";
public static final java.lang.String METERING_MODE_SPOT_SIZE_STD = "std";
public static final java.lang.String MOVIE_ANTI_HAND_BLUR_MODE_ACTIVE = "active";
public static final java.lang.String MOVIE_ANTI_HAND_BLUR_MODE_OFF = "off";
public static final java.lang.String MOVIE_ANTI_HAND_BLUR_MODE_STANDARD = "standard";
public static final java.lang.String ND_FILTER_AUTO = "auto";
public static final java.lang.String ND_FILTER_OFF = "off";
public static final java.lang.String ND_FILTER_ON = "on";
public static final java.lang.String PICTURE_EFFECT_HDR_ART = "hdr-art";
public static final java.lang.String PICTURE_EFFECT_ILLUST = "illust";
public static final java.lang.String PICTURE_EFFECT_MINIATURE = "miniature";
public static final java.lang.String PICTURE_EFFECT_MINIATURE_FOCUS_AREA_AUTO = "auto";
public static final java.lang.String PICTURE_EFFECT_MINIATURE_FOCUS_AREA_HCENTER = "hcenter";
public static final java.lang.String PICTURE_EFFECT_MINIATURE_FOCUS_AREA_LEFT = "left";
public static final java.lang.String PICTURE_EFFECT_MINIATURE_FOCUS_AREA_LOWER = "lower";
public static final java.lang.String PICTURE_EFFECT_MINIATURE_FOCUS_AREA_RIGHT = "right";
public static final java.lang.String PICTURE_EFFECT_MINIATURE_FOCUS_AREA_UPPER = "upper";
public static final java.lang.String PICTURE_EFFECT_MINIATURE_FOCUS_AREA_VCENTER = "vcenter";
public static final java.lang.String PICTURE_EFFECT_OFF = "off";
public static final java.lang.String PICTURE_EFFECT_PART_COLOR = "part-color";
public static final java.lang.String PICTURE_EFFECT_PART_COLOR_EFFECT_BLUE = "blue";
public static final java.lang.String PICTURE_EFFECT_PART_COLOR_EFFECT_GREEN = "green";
public static final java.lang.String PICTURE_EFFECT_PART_COLOR_EFFECT_RED = "red";
public static final java.lang.String PICTURE_EFFECT_PART_COLOR_EFFECT_YELLOW = "yellow";
public static final java.lang.String PICTURE_EFFECT_POP_COLOR = "pop-color";
public static final java.lang.String PICTURE_EFFECT_POSTERIZATION = "posterization";
public static final java.lang.String PICTURE_EFFECT_POSTERIZATION_EFFECT_COLOR = "posterization-color";
public static final java.lang.String PICTURE_EFFECT_POSTERIZATION_EFFECT_MONO = "posterization-mono";
public static final java.lang.String PICTURE_EFFECT_RETRO_PHOTO = "retro-photo";
public static final java.lang.String PICTURE_EFFECT_RICHTONE_MONO = "richtone-mono";
public static final java.lang.String PICTURE_EFFECT_ROUGH_MONO = "rough-mono";
public static final java.lang.String PICTURE_EFFECT_SOFT_FOCUS = "soft-focus";
public static final java.lang.String PICTURE_EFFECT_SOFT_HIGH_KEY = "soft-high-key";
public static final java.lang.String PICTURE_EFFECT_SOFT_HIGH_KEY_EFFECT_BLUE = "blue";
public static final java.lang.String PICTURE_EFFECT_SOFT_HIGH_KEY_EFFECT_GREEN = "green";
public static final java.lang.String PICTURE_EFFECT_SOFT_HIGH_KEY_EFFECT_PINK = "pink";
public static final java.lang.String PICTURE_EFFECT_TOY_CAMERA = "toy-camera";
public static final java.lang.String PICTURE_EFFECT_TOY_CAMERA_EFFECT_COOL = "cool";
public static final java.lang.String PICTURE_EFFECT_TOY_CAMERA_EFFECT_GREEN = "green";
public static final java.lang.String PICTURE_EFFECT_TOY_CAMERA_EFFECT_MAGENTA = "magenta";
public static final java.lang.String PICTURE_EFFECT_TOY_CAMERA_EFFECT_NORMAL = "normal";
public static final java.lang.String PICTURE_EFFECT_TOY_CAMERA_EFFECT_WARM = "warm";
public static final java.lang.String PICTURE_EFFECT_WATERCOLOR = "watercolor";
public static final java.lang.String PICTURE_STORAGE_FMT_JPEG = "jpeg";
public static final java.lang.String PICTURE_STORAGE_FMT_RAW = "raw";
public static final java.lang.String PICTURE_STORAGE_FMT_RAWJPEG = "rawjpeg";
public static final java.lang.String PREVIEW_MAGNIFICATION_OFF = "off";
public static final java.lang.String PREVIEW_MAGNIFICATION_ON = "on";
public static final java.lang.String PRO_COLOR_MODE_NEUTRAL = "pro-neutral";
public static final java.lang.String PRO_COLOR_MODE_VIVID = "pro-vivid";
public static final java.lang.String QUICK_AF_C_WO_AEL = "afc_woaf";
public static final java.lang.String QUICK_AF_WI_AEL = "af_wiae";
public static final java.lang.String QUICK_AF_WO_AEL = "af_woaf";
public static final java.lang.String RAW_REC_MODE_COMPRESS = "compress";
public static final java.lang.String RAW_REC_MODE_UNCOMPRESS = "uncompress";
public static final java.lang.String RED_EYE_REDUCTION_MODE_AUTO = "auto";
public static final java.lang.String RED_EYE_REDUCTION_MODE_OFF = "off";
public static final java.lang.String RED_EYE_REDUCTION_MODE_ON = "on";
public static final java.lang.String SCENE_MODE_ADVANCE_SPORTS = "advance-sports";
public static final java.lang.String SCENE_MODE_ANTI_MOTION_BLUR = "anti-motion-blur";
public static final java.lang.String SCENE_MODE_APERTURE_PRIORITY = "aperture-priority";
public static final java.lang.String SCENE_MODE_AUTO_WO_SR = "auto-wo-sr";
public static final java.lang.String SCENE_MODE_BACKGROUND_DEFOCUS = "background-defocus";
public static final java.lang.String SCENE_MODE_BACK_LIGHT = "back-light";
public static final java.lang.String SCENE_MODE_CONT_PRIORITY_AE = "cont-priority-ae";
public static final java.lang.String SCENE_MODE_CONT_PRIORITY_AE_CROP = "cont-priority-ae-crop";
public static final java.lang.String SCENE_MODE_GOURMET = "gourmet";
public static final java.lang.String SCENE_MODE_HAND_HELD_TWILIGHT = "hand-held-twilight";
public static final java.lang.String SCENE_MODE_HIGH_SENSITIVITY = "high-sensitivity";
public static final java.lang.String SCENE_MODE_HIGH_SPEED_SHUTTER = "high-speed-shutter";
public static final java.lang.String SCENE_MODE_LOW_LIGHT = "low-light";
public static final java.lang.String SCENE_MODE_MACRO = "macro";
public static final java.lang.String SCENE_MODE_MAGNIFIER = "magnifier";
public static final java.lang.String SCENE_MODE_MANUAL_EXPOSURE = "manual-exposure";
public static final java.lang.String SCENE_MODE_MY_PHOTO_STYLE = "my-photo-style";
public static final java.lang.String SCENE_MODE_MY_PHOTO_STYLE_IN_PREMIER = "my-photo-style-in-premier";
public static final java.lang.String SCENE_MODE_NIGHT_SHOT = "night-shot";
public static final java.lang.String SCENE_MODE_PET = "pet";
public static final java.lang.String SCENE_MODE_PICTURE_EFFECT = "picture-effect";
public static final java.lang.String SCENE_MODE_PROGRAM_AUTO = "program-auto";
public static final java.lang.String SCENE_MODE_SHUTTER_PRIORITY = "shutter-speed";
public static final java.lang.String SCENE_MODE_SOFT_SKIN = "soft-skin";
public static final java.lang.String SCENE_MODE_SPOTLIGHT = "spotlight";
public static final java.lang.String SCENE_MODE_SUNRISE_SUNSET = "sunrise-sunset";
public static final java.lang.String SCENE_MODE_SUPERIOR_AUTO = "superior_auto";
public static final java.lang.String SCENE_MODE_SUPERIOR_AUTO_2 = "superior-auto";
public static final java.lang.String SCENE_MODE_ULTRA_SENSITIVITY = "ultra-sensitivity";
public static final java.lang.String SCENE_MODE_UNDERWATER = "underwater";
public static final java.lang.String SHOOTING_PREVIEW_MODE_IRIS = "iris";
public static final java.lang.String SHOOTING_PREVIEW_MODE_IRIS_SS_ISO = "iris_ss_iso";
public static final java.lang.String SHOOTING_PREVIEW_MODE_IRIS_SS_ISO_AEUNLOCK = "iris_ss_iso_aeunlock";
public static final java.lang.String SHOOTING_PREVIEW_MODE_OFF = "off";
public static final java.lang.String SLOW_SHUTTER_LIVEVIEW_MODE_OFF = "off";
public static final java.lang.String SLOW_SHUTTER_LIVEVIEW_MODE_ON = "on";
public static final java.lang.String SOFT_SKIN_EFFECT_HIGH = "high";
public static final java.lang.String SOFT_SKIN_EFFECT_LOW = "low";
public static final java.lang.String SOFT_SKIN_EFFECT_MIDDLE = "middle";
public static final java.lang.String SOFT_SKIN_EFFECT_OFF = "off";
public static final java.lang.String TRACKING_FOCUS_OFF = "off";
public static final java.lang.String TRACKING_FOCUS_ON = "on";
public static final java.lang.String TRIGGER_AFL = "trigger_afl";
public static final java.lang.String TRIGGER_AF_MF_CHANGE = "trigger_af_mf_change";
public static final java.lang.String TRIGGER_AF_ON = "trigger_af_on";
public static final java.lang.String TRIGGER_ENTER = "trigger_enter";
public static final java.lang.String TRIGGER_EYE_PRIORITY_AF = "trigger_eye_priority_af";
public static final java.lang.String TRIGGER_EYE_START = "trigger_eye_start";
public static final java.lang.String WHITE_BALANCE_COLOR_TEMP = "color-temp";
public static final java.lang.String WHITE_BALANCE_CUSTOM = "custom";
public static final java.lang.String WHITE_BALANCE_FLASH = "flash";
public static final java.lang.String WHITE_BALANCE_FLUORESCENT_COOLWHITE = "fluorescent-coolwhite";
public static final java.lang.String WHITE_BALANCE_FLUORESCENT_DAYLIGHT = "fluorescent-daylight";
public static final java.lang.String WHITE_BALANCE_FLUORESCENT_DAYWHITE = "fluorescent-daywhite";
public static final java.lang.String WHITE_BALANCE_UNDERWATER_AUTO = "underwater-auto";
public static final java.lang.String WHITE_BALANCE_UNDERWATER_BLUE = "underwater-blue";
public static final java.lang.String WHITE_BALANCE_UNDERWATER_GREEN = "underwater-green";
public static final java.lang.String ZOOM_DRIVE_TYPE_AUTO = "auto";
public static final java.lang.String ZOOM_DRIVE_TYPE_DIGITAL = "digital";
public static final java.lang.String ZOOM_DRIVE_TYPE_OPTICAL = "optical";
public  java.lang.String getAngle() { throw new RuntimeException(); }
public  int getAntiHandBlurFocalLength() { throw new RuntimeException(); }
public  java.lang.String getAntiHandBlurInfo() { throw new RuntimeException(); }
public  java.lang.String getAntiHandBlurMode() { throw new RuntimeException(); }
public  int getAperture() { throw new RuntimeException(); }
public  java.lang.String getApertureStfLevel() { throw new RuntimeException(); }
public  java.lang.String getApertureStfMode() { throw new RuntimeException(); }
public  java.lang.String getApscMode() { throw new RuntimeException(); }
public  java.lang.String getAutoExposureLock() { throw new RuntimeException(); }
public  java.lang.String getAutoFocusMode() { throw new RuntimeException(); }
public  int getAutoShutterSpeedLowLimit() { throw new RuntimeException(); }
public  boolean getAutoWhiteBalanceLock() { throw new RuntimeException(); }
public  java.lang.String getBracketMode() { throw new RuntimeException(); }
public  java.lang.String getBracketOrder() { throw new RuntimeException(); }
public  java.lang.String getBracketStepPeriod() { throw new RuntimeException(); }
public  java.lang.String getBurstDriveButtonReleaseBehave() { throw new RuntimeException(); }
public  java.lang.String getBurstDriveSpeed() { throw new RuntimeException(); }
public  int getCameraGain() { throw new RuntimeException(); }
public  java.lang.String getCinemaTone() { throw new RuntimeException(); }
public  int getColorCompensationForWhiteBalance() { throw new RuntimeException(); }
public  int getColorDepth(java.lang.String a0) { throw new RuntimeException(); }
public  java.lang.String getColorMode() { throw new RuntimeException(); }
public  java.lang.String getColorSelectMode() { throw new RuntimeException(); }
public  java.lang.String getColorSpace() { throw new RuntimeException(); }
public  int getColorTemperatureForWhiteBalance() { throw new RuntimeException(); }
public  int getContrast() { throw new RuntimeException(); }
public  int getCustomWhiteBalance() { throw new RuntimeException(); }
public  int getDROLevel() { throw new RuntimeException(); }
public  java.lang.String getDROMode() { throw new RuntimeException(); }
public  boolean getDigitalZoomMode(java.lang.String a0) { throw new RuntimeException(); }
public  java.lang.String getDriveMode() { throw new RuntimeException(); }
public  java.lang.String getExposureBracketMode() { throw new RuntimeException(); }
public  int getExposureBracketPeriod() { throw new RuntimeException(); }
public  java.lang.String getFaceDetectionMode() { throw new RuntimeException(); }
public  int getFlashCompensation() { throw new RuntimeException(); }
public  float getFlashCompensationStep() { throw new RuntimeException(); }
public  java.lang.String getFlashType() { throw new RuntimeException(); }
public  java.lang.String getFocusAreaFlexibleSpotSize() { throw new RuntimeException(); }
public  java.lang.String getFocusAreaMode() { throw new RuntimeException(); }
public  android.util.Pair getFocusPoint() { throw new RuntimeException(); }
public  int getFocusPointIndex() { throw new RuntimeException(); }
public  int getHDRExposureDifferenceLevel() { throw new RuntimeException(); }
public  float getHDRExposureDifferenceLevelStep() { throw new RuntimeException(); }
public  java.lang.String getHDRMode() { throw new RuntimeException(); }
public  int getISOAutoMax() { throw new RuntimeException(); }
public  int getISOAutoMin() { throw new RuntimeException(); }
public  int getISOSensitivity() { throw new RuntimeException(); }
public  java.lang.String getImageAspectRatio() { throw new RuntimeException(); }
public  android.hardware.Camera.Size getImagePixelSize(java.lang.String a0, java.lang.String a1) { throw new RuntimeException(); }
public  java.lang.String getImageSize() { throw new RuntimeException(); }
public  int getIntervalRecTime() { throw new RuntimeException(); }
public  java.lang.String getIsoAutoMinShutterSpeedMode() { throw new RuntimeException(); }
public  android.util.Pair getIsoAutoMinShutterSpeedValue() { throw new RuntimeException(); }
public  boolean getLensCorrection() { throw new RuntimeException(); }
public  int getLensCorrectionLevel(java.lang.String a0) { throw new RuntimeException(); }
public  int getLightBalanceForWhiteBalance() { throw new RuntimeException(); }
public  boolean getLongExposureNR() { throw new RuntimeException(); }
public  int getMaxColorCompensationForWhiteBalance() { throw new RuntimeException(); }
public  int getMaxColorDepth(java.lang.String a0) { throw new RuntimeException(); }
public  int getMaxColorSelectChannels() { throw new RuntimeException(); }
public  int getMaxColorTemperatureForWhiteBalance() { throw new RuntimeException(); }
public  int getMaxContrast() { throw new RuntimeException(); }
public  int getMaxDROLevel() { throw new RuntimeException(); }
public  int getMaxDigitalZoomMagnification(java.lang.String a0) { throw new RuntimeException(); }
public  int getMaxFlashCompensation() { throw new RuntimeException(); }
public  int getMaxFocusDriveSpeed() { throw new RuntimeException(); }
public  int getMaxFocusShift() { throw new RuntimeException(); }
public  int getMaxHDRExposureDifferenceLevel() { throw new RuntimeException(); }
public  int getMaxLensCorrectionLevel(java.lang.String a0) { throw new RuntimeException(); }
public  int getMaxLightBalanceForWhiteBalance() { throw new RuntimeException(); }
public  int getMaxNumDetectedFaces() { throw new RuntimeException(); }
public  int getMaxNumOfBurstPicture() { throw new RuntimeException(); }
public  int getMaxPictureEffectHDRArtEffectLevel() { throw new RuntimeException(); }
public  int getMaxPictureEffectIllustEffectLevel() { throw new RuntimeException(); }
public  int getMaxPictureEffectRoughMonoEffectLevel() { throw new RuntimeException(); }
public  int getMaxPictureEffectSoftFocusEffectLevel() { throw new RuntimeException(); }
public  int getMaxPictureEffectWaterColorEffectLevel() { throw new RuntimeException(); }
public  int getMaxSaturation() { throw new RuntimeException(); }
public  int getMaxSharpness() { throw new RuntimeException(); }
public  int getMaxSharpnessGain() { throw new RuntimeException(); }
public  int getMaxToyCameraTuning() { throw new RuntimeException(); }
public  int getMaxWhiteBalanceShiftCC() { throw new RuntimeException(); }
public  int getMaxWhiteBalanceShiftLB() { throw new RuntimeException(); }
public  int getMaxZoomSpeed() { throw new RuntimeException(); }
public  java.lang.String getMeteringMode() { throw new RuntimeException(); }
public  java.lang.String getMeteringModePoint() { throw new RuntimeException(); }
public  java.lang.String getMeteringModeSpotSize() { throw new RuntimeException(); }
public  int getMinColorCompensationForWhiteBalance() { throw new RuntimeException(); }
public  int getMinColorDepth(java.lang.String a0) { throw new RuntimeException(); }
public  int getMinColorTemperatureForWhiteBalance() { throw new RuntimeException(); }
public  int getMinContrast() { throw new RuntimeException(); }
public  int getMinFlashCompensation() { throw new RuntimeException(); }
public  int getMinFocusShift() { throw new RuntimeException(); }
public  int getMinHDRExposureDifferenceLevel() { throw new RuntimeException(); }
public  int getMinLensCorrectionLevel(java.lang.String a0) { throw new RuntimeException(); }
public  int getMinLightBalanceForWhiteBalance() { throw new RuntimeException(); }
public  int getMinPictureEffectHDRArtEffectLevel() { throw new RuntimeException(); }
public  int getMinPictureEffectIllustEffectLevel() { throw new RuntimeException(); }
public  int getMinPictureEffectRoughMonoEffectLevel() { throw new RuntimeException(); }
public  int getMinPictureEffectSoftFocusEffectLevel() { throw new RuntimeException(); }
public  int getMinPictureEffectWaterColorEffectLevel() { throw new RuntimeException(); }
public  int getMinSaturation() { throw new RuntimeException(); }
public  int getMinSharpness() { throw new RuntimeException(); }
public  int getMinSharpnessGain() { throw new RuntimeException(); }
public  int getMinToyCameraTuning() { throw new RuntimeException(); }
public  int getMinWhiteBalanceShiftCC() { throw new RuntimeException(); }
public  int getMinWhiteBalanceShiftLB() { throw new RuntimeException(); }
public  boolean getMotionShotMode() { throw new RuntimeException(); }
public  int getMovieAntiHandBlurFocalLength() { throw new RuntimeException(); }
public  java.lang.String getMovieAntiHandBlurInfo() { throw new RuntimeException(); }
public  java.lang.String getMovieAntiHandBlurMode() { throw new RuntimeException(); }
public  boolean getMultiShootNRMode() { throw new RuntimeException(); }
public  java.lang.String getNDFilter() { throw new RuntimeException(); }
public  int getNumOfBracketPicture() { throw new RuntimeException(); }
public  int getNumOfBurstPicture() { throw new RuntimeException(); }
public  int getNumOfCustomWhiteBalance() { throw new RuntimeException(); }
public  boolean getOVFPreviewMode() { throw new RuntimeException(); }
public  int getPictureControlExposureShift() { throw new RuntimeException(); }
public  java.lang.String getPictureEffect() { throw new RuntimeException(); }
public  int getPictureEffectHDRArtEffectLevel() { throw new RuntimeException(); }
public  int getPictureEffectIllustEffectLevel() { throw new RuntimeException(); }
public  java.lang.String getPictureEffectMiniatureFocusArea() { throw new RuntimeException(); }
public  java.lang.String getPictureEffectPartColorEffect() { throw new RuntimeException(); }
public  java.lang.String getPictureEffectPosterizationEffect() { throw new RuntimeException(); }
public  int getPictureEffectRoughMonoEffectLevel() { throw new RuntimeException(); }
public  int getPictureEffectSoftFocusEffectLevel() { throw new RuntimeException(); }
public  java.lang.String getPictureEffectSoftHighKeyEffect() { throw new RuntimeException(); }
public  java.lang.String getPictureEffectSoftHightKeyEffect() { throw new RuntimeException(); }
public  java.lang.String getPictureEffectToyCameraEffect() { throw new RuntimeException(); }
public  int getPictureEffectWaterColorEffectLevel() { throw new RuntimeException(); }
public  java.lang.String getPictureStorageFormat() { throw new RuntimeException(); }
public  boolean getPreviewMagnificationOnManualFocus() { throw new RuntimeException(); }
public  int getPreviewMagnificationTimeOnManualFocus() { throw new RuntimeException(); }
public  java.lang.String getProColorMode() { throw new RuntimeException(); }
public  int[] getRGBMatrix() { throw new RuntimeException(); }
public  java.lang.String getRawRecMode() { throw new RuntimeException(); }
public  java.lang.String getRedEyeReductionMode() { throw new RuntimeException(); }
public  boolean getRemoteControlMode() { throw new RuntimeException(); }
public  int getSaturation() { throw new RuntimeException(); }
public  int getSelfTimer() { throw new RuntimeException(); }
public  int getSharpness() { throw new RuntimeException(); }
public  int getSharpnessGain() { throw new RuntimeException(); }
public  boolean getSharpnessGainMode() { throw new RuntimeException(); }
public  java.lang.String getShootingPreviewMode() { throw new RuntimeException(); }
public  android.util.Pair getShutterSpeed() { throw new RuntimeException(); }
public  java.lang.String getSlowShutterLiveviewMode() { throw new RuntimeException(); }
public  java.lang.String getSoftSkinEffect() { throw new RuntimeException(); }
public  java.util.List getSupportedAngle() { throw new RuntimeException(); }
public  java.util.List getSupportedAntiHandBlurInfos() { throw new RuntimeException(); }
public  java.util.List getSupportedAntiHandBlurModes() { throw new RuntimeException(); }
public  java.util.List getSupportedApertureStfLevel() { throw new RuntimeException(); }
public  java.util.List getSupportedApertureStfMode() { throw new RuntimeException(); }
public  java.util.List getSupportedAutoExposureLocks() { throw new RuntimeException(); }
public  java.util.List getSupportedAutoFocusModes() { throw new RuntimeException(); }
public  java.util.List getSupportedAutoFocusStartTriggers() { throw new RuntimeException(); }
public  java.util.List getSupportedBracketModes() { throw new RuntimeException(); }
public  java.util.List getSupportedBracketOrders() { throw new RuntimeException(); }
public  java.util.List getSupportedBracketStepPeriods() { throw new RuntimeException(); }
public  java.util.List getSupportedBurstDriveButtonReleaseBehaves() { throw new RuntimeException(); }
public  java.util.List getSupportedBurstDriveSpeeds() { throw new RuntimeException(); }
public  java.util.List getSupportedCameraGains() { throw new RuntimeException(); }
public  java.util.List getSupportedCinemaTones() { throw new RuntimeException(); }
public  java.util.List getSupportedColorDepthTypes() { throw new RuntimeException(); }
public  java.util.List getSupportedColorModes() { throw new RuntimeException(); }
public  java.util.List getSupportedColorSelectModes() { throw new RuntimeException(); }
public  java.util.List getSupportedColorSpaces() { throw new RuntimeException(); }
public  java.util.List getSupportedDROModes() { throw new RuntimeException(); }
public  java.util.List getSupportedDigitalZoomTypes() { throw new RuntimeException(); }
public  java.util.List getSupportedDriveModes() { throw new RuntimeException(); }
public  java.util.List getSupportedExpandedISOSensitivities() { throw new RuntimeException(); }
public  java.util.List getSupportedExposureBracketModes() { throw new RuntimeException(); }
public  java.util.List getSupportedExposureBracketPeriods() { throw new RuntimeException(); }
public  java.util.List getSupportedFaceDetectionModes() { throw new RuntimeException(); }
public  java.util.List getSupportedFlashTypes() { throw new RuntimeException(); }
public  java.util.List getSupportedFlipModes() { throw new RuntimeException(); }
public  java.util.List getSupportedFocusAreaFlexibleSpotSizes() { throw new RuntimeException(); }
public  java.util.List getSupportedFocusAreaModes() { throw new RuntimeException(); }
public  java.util.List getSupportedHDRModes() { throw new RuntimeException(); }
public  java.util.List getSupportedISOAutoMaxMin() { throw new RuntimeException(); }
public  java.util.List getSupportedISOSensitivities() { throw new RuntimeException(); }
public  java.util.List getSupportedISOSensitivitiesForMultiShootNR() { throw new RuntimeException(); }
public  java.util.List getSupportedImageAspectRatios() { throw new RuntimeException(); }
public  java.util.List getSupportedImageSizes() { throw new RuntimeException(); }
public  java.util.List getSupportedIntervalRecTime() { throw new RuntimeException(); }
public  java.util.List getSupportedIsoAutoMinShutterSpeedModes() { throw new RuntimeException(); }
public  java.util.List getSupportedIsoAutoMinShutterSpeedValues() { throw new RuntimeException(); }
public  java.util.List getSupportedJpegQualities() { throw new RuntimeException(); }
public  java.util.List getSupportedLensCorrections() { throw new RuntimeException(); }
public  java.util.List getSupportedMeteringModePoints() { throw new RuntimeException(); }
public  java.util.List getSupportedMeteringModeSpotSizes() { throw new RuntimeException(); }
public  java.util.List getSupportedMeteringModes() { throw new RuntimeException(); }
public  java.util.List getSupportedMovieAntiHandBlurInfos() { throw new RuntimeException(); }
public  java.util.List getSupportedMovieAntiHandBlurModes() { throw new RuntimeException(); }
public  java.util.List getSupportedNDFilters() { throw new RuntimeException(); }
public  java.util.List getSupportedNumsOfBracketPicture() { throw new RuntimeException(); }
public  java.util.List getSupportedPictureEffectMiniatureFocusAreas() { throw new RuntimeException(); }
public  java.util.List getSupportedPictureEffectPartColorEffects() { throw new RuntimeException(); }
public  java.util.List getSupportedPictureEffectPosterizationEffects() { throw new RuntimeException(); }
public  java.util.List getSupportedPictureEffectSoftHighKeyEffects() { throw new RuntimeException(); }
public  java.util.List getSupportedPictureEffectSoftHightKeyEffects() { throw new RuntimeException(); }
public  java.util.List getSupportedPictureEffectToyCameraEffects() { throw new RuntimeException(); }
public  java.util.List getSupportedPictureEffects() { throw new RuntimeException(); }
public  java.util.List getSupportedPictureStorageFormats() { throw new RuntimeException(); }
public  java.util.List getSupportedPreviewMagnification() { throw new RuntimeException(); }
public  java.util.List getSupportedProColorModes() { throw new RuntimeException(); }
public  java.util.List getSupportedQuickAutoFocus() { throw new RuntimeException(); }
public  java.util.List getSupportedRawRecModes() { throw new RuntimeException(); }
public  java.util.List getSupportedRedEyeReductionModes() { throw new RuntimeException(); }
public  java.util.List getSupportedSelfTimers() { throw new RuntimeException(); }
public  java.util.List getSupportedShootingPreviewModes() { throw new RuntimeException(); }
public  java.util.List getSupportedSoftSkinEffects() { throw new RuntimeException(); }
public  java.util.List getSupportedTrackingFocusModes() { throw new RuntimeException(); }
public  java.util.List getSupportedZoomDriveTypes() { throw new RuntimeException(); }
public  int getToyCameraTuning() { throw new RuntimeException(); }
public  java.lang.String getTrackingFocus() { throw new RuntimeException(); }
public  int getWhiteBalanceShiftCC() { throw new RuntimeException(); }
public  int getWhiteBalanceShiftLB() { throw new RuntimeException(); }
public  boolean getWhiteBalanceShiftMode() { throw new RuntimeException(); }
public  java.lang.String getZoomDriveType() { throw new RuntimeException(); }
public  boolean isApscModeSupported() { throw new RuntimeException(); }
public  boolean isAutoWhiteBalanceLockSupported() { throw new RuntimeException(); }
public  boolean isCustomWhiteBalanceInRange() { throw new RuntimeException(); }
public  boolean isDirectShutterSupported() { throw new RuntimeException(); }
public  boolean isExtendedGammaTableSupported() { throw new RuntimeException(); }
public  boolean isFlip(java.lang.String a0) { throw new RuntimeException(); }
public  boolean isFocusDriveSupported() { throw new RuntimeException(); }
public  boolean isPictureControlExposureShiftSupported() { throw new RuntimeException(); }
public  boolean isRGBMatrixSupported() { throw new RuntimeException(); }
public  boolean isSharpnessGainModeSupported() { throw new RuntimeException(); }
public  boolean isSilentShutterMode() { throw new RuntimeException(); }
public  boolean isSupportedAutoShutterSpeedLowLimit() { throw new RuntimeException(); }
public  boolean isSupportedExifInfo() { throw new RuntimeException(); }
public  boolean isSupportedFocalLengthNotify() { throw new RuntimeException(); }
public  boolean isSupportedFocusHold() { throw new RuntimeException(); }
public  boolean isSupportedFocusShift() { throw new RuntimeException(); }
public  boolean isSupportedForceExposureControlMode() { throw new RuntimeException(); }
public  boolean isSupportedLensInfo() { throw new RuntimeException(); }
public  boolean isSupportedLongExposureNR() { throw new RuntimeException(); }
public  boolean isSupportedMotionShotMode() { throw new RuntimeException(); }
public  boolean isSupportedOVFPreviewMode() { throw new RuntimeException(); }
public  boolean isSupportedPreviewAnalize() { throw new RuntimeException(); }
public  boolean isSupportedRemoteControlMode() { throw new RuntimeException(); }
public  boolean isSupportedSilentShutterMode() { throw new RuntimeException(); }
public  boolean isSupportedSlowShutterLiveviewMode() { throw new RuntimeException(); }
public  boolean isSupportedToggleFocusMode() { throw new RuntimeException(); }
public  boolean isWhiteBalanceShiftModeSupported() { throw new RuntimeException(); }
public  void setAngle(java.lang.String a0) { throw new RuntimeException(); }
public  void setAntiHandBlurFocalLength(int a0) { throw new RuntimeException(); }
public  void setAntiHandBlurInfo(java.lang.String a0) { throw new RuntimeException(); }
public  void setAntiHandBlurMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setApertureStfLevel(java.lang.String a0) { throw new RuntimeException(); }
public  void setApertureStfMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setApscMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setAutoExposureLock(java.lang.String a0) { throw new RuntimeException(); }
public  void setAutoFocusMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setAutoShutterSpeedLowLimit(int a0) { throw new RuntimeException(); }
public  void setAutoWhiteBalanceLock(boolean a0) { throw new RuntimeException(); }
public  void setBracketMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setBracketOrder(java.lang.String a0) { throw new RuntimeException(); }
public  void setBracketStepPeriod(java.lang.String a0) { throw new RuntimeException(); }
public  void setBurstDriveButtonReleaseBehave(java.lang.String a0) { throw new RuntimeException(); }
public  void setBurstDriveSpeed(java.lang.String a0) { throw new RuntimeException(); }
public  void setCameraGain(int a0) { throw new RuntimeException(); }
public  void setCinemaTone(java.lang.String a0) { throw new RuntimeException(); }
public  void setColorCompensationForWhiteBalance(int a0) { throw new RuntimeException(); }
public  void setColorDepth(java.lang.String a0, int a1) { throw new RuntimeException(); }
public  void setColorMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setColorSelectMode(java.lang.String a0, int[] a1) { throw new RuntimeException(); }
public  void setColorSpace(java.lang.String a0) { throw new RuntimeException(); }
public  void setColorTemperatureForWhiteBalance(int a0) { throw new RuntimeException(); }
public  void setContrast(int a0) { throw new RuntimeException(); }
public  void setCustomWhiteBalance(int a0) { throw new RuntimeException(); }
public  void setDROLevel(int a0) { throw new RuntimeException(); }
public  void setDROMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setDigitalZoomMode(java.lang.String a0, boolean a1) { throw new RuntimeException(); }
public  void setDriveMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setExposureBracketMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setExposureBracketPeriod(int a0) { throw new RuntimeException(); }
public  void setFaceDetectionMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setFaceFrameRendering(boolean a0) { throw new RuntimeException(); }
public  void setFlashCompensation(int a0) { throw new RuntimeException(); }
public  void setFlashType(java.lang.String a0) { throw new RuntimeException(); }
public  void setFlip(java.lang.String a0, boolean a1) { throw new RuntimeException(); }
public  void setFocusAreaFlexibleSpotSize(java.lang.String a0) { throw new RuntimeException(); }
public  void setFocusAreaMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setFocusPoint(int a0) { throw new RuntimeException(); }
public  void setFocusPoint(int a0, int a1) { throw new RuntimeException(); }
public  void setHDRExposureDifferenceLevel(int a0) { throw new RuntimeException(); }
public  void setHDRMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setISOAutoMax(int a0) { throw new RuntimeException(); }
public  void setISOAutoMin(int a0) { throw new RuntimeException(); }
public  void setISOSensitivity(int a0) { throw new RuntimeException(); }
public  void setImageAspectRatio(java.lang.String a0) { throw new RuntimeException(); }
public  void setImageSize(java.lang.String a0) { throw new RuntimeException(); }
public  void setIntervalRecTime(int a0) { throw new RuntimeException(); }
public  void setIsoAutoMinShutterSpeedMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setIsoAutoMinShutterSpeedValue(android.util.Pair a0) { throw new RuntimeException(); }
public  void setLensCorrection(boolean a0) { throw new RuntimeException(); }
public  void setLensCorrectionLevel(java.lang.String a0, int a1) { throw new RuntimeException(); }
public  void setLightBalanceForWhiteBalance(int a0) { throw new RuntimeException(); }
public  void setLongExposureNR(boolean a0) { throw new RuntimeException(); }
public  void setMeteringMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setMeteringModePoint(java.lang.String a0) { throw new RuntimeException(); }
public  void setMeteringModeSpotSize(java.lang.String a0) { throw new RuntimeException(); }
public  void setMotionShotMode(boolean a0) { throw new RuntimeException(); }
public  void setMovieAntiHandBlurFocalLength(int a0) { throw new RuntimeException(); }
public  void setMovieAntiHandBlurInfo(java.lang.String a0) { throw new RuntimeException(); }
public  void setMovieAntiHandBlurMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setMultiShootNRMode(boolean a0) { throw new RuntimeException(); }
public  void setNDFilter(java.lang.String a0) { throw new RuntimeException(); }
public  void setNumOfBracketPicture(int a0) { throw new RuntimeException(); }
public  void setNumOfBurstPicture(int a0) { throw new RuntimeException(); }
public  void setOVFPreviewMode(boolean a0) { throw new RuntimeException(); }
public  void setPictureControlExposureShift(int a0) { throw new RuntimeException(); }
public  void setPictureEffect(java.lang.String a0) { throw new RuntimeException(); }
public  void setPictureEffectHDRArtEffectLevel(int a0) { throw new RuntimeException(); }
public  void setPictureEffectIllustEffectLevel(int a0) { throw new RuntimeException(); }
public  void setPictureEffectMiniatureFocusArea(java.lang.String a0) { throw new RuntimeException(); }
public  void setPictureEffectPartColorEffect(java.lang.String a0) { throw new RuntimeException(); }
public  void setPictureEffectPosterizationEffect(java.lang.String a0) { throw new RuntimeException(); }
public  void setPictureEffectRoughMonoEffectLevel(int a0) { throw new RuntimeException(); }
public  void setPictureEffectSoftFocusEffectLevel(int a0) { throw new RuntimeException(); }
public  void setPictureEffectSoftHighKeyEffect(java.lang.String a0) { throw new RuntimeException(); }
public  void setPictureEffectSoftHightKeyEffect(java.lang.String a0) { throw new RuntimeException(); }
public  void setPictureEffectToyCameraEffect(java.lang.String a0) { throw new RuntimeException(); }
public  void setPictureEffectWaterColorEffectLevel(int a0) { throw new RuntimeException(); }
public  void setPictureStorageFormat(java.lang.String a0) { throw new RuntimeException(); }
public  void setProColorMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setRGBMatrix(int[] a0) { throw new RuntimeException(); }
public  void setRawRecMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setRedEyeReductionMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setRemoteControlMode(boolean a0) { throw new RuntimeException(); }
public  void setSaturation(int a0) { throw new RuntimeException(); }
public  void setSelfTimer(int a0) { throw new RuntimeException(); }
public  void setSharpness(int a0) { throw new RuntimeException(); }
public  void setSharpnessGain(int a0) { throw new RuntimeException(); }
public  void setSharpnessGainMode(boolean a0) { throw new RuntimeException(); }
public  void setShootingPreviewMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setSilentShutterMode(boolean a0) { throw new RuntimeException(); }
public  void setSlowShutterLiveviewMode(java.lang.String a0) { throw new RuntimeException(); }
public  void setSoftSkinEffect(java.lang.String a0) { throw new RuntimeException(); }
public  void setToyCameraTuning(int a0) { throw new RuntimeException(); }
public  void setTrackingFocus(java.lang.String a0) { throw new RuntimeException(); }
public  void setWhiteBalanceShiftCC(int a0) { throw new RuntimeException(); }
public  void setWhiteBalanceShiftLB(int a0) { throw new RuntimeException(); }
public  void setWhiteBalanceShiftMode(boolean a0) { throw new RuntimeException(); }
public  void setZoomDriveType(java.lang.String a0) { throw new RuntimeException(); }
public  void tryIgnoreInhibit() { throw new RuntimeException(); }
}
public static class ExternalFlashInfo {
public boolean afLightAutoStatus;
public boolean hssStatus;
public boolean redEyeReductionStatus;
public boolean wirelessStatus;
public ExternalFlashInfo() {}
}
public static class FocusAreaInfos {
public java.lang.String focusAreaMode;
public com.sony.scalar.hardware.CameraEx.FocusAreaRectInfo[] rectInfos;
public FocusAreaInfos() {}
}
public static interface MeteringModeInfoListener {
void onChanged(com.sony.scalar.hardware.CameraEx.MeteringModeInfo a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface ShutterSpeedChangeListener {
void onShutterSpeedChange(com.sony.scalar.hardware.CameraEx.ShutterSpeedInfo a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface PictureReviewStartListener {
void onStart(com.sony.scalar.hardware.CameraEx a0);
}
public static interface SettingChangedListener {
public static final int TYPE_AE_LOCK = 4;
public static final int TYPE_ANGLE = 30;
public static final int TYPE_ANTI_HAND_BLUR_INFO = 28;
public static final int TYPE_ANTI_HAND_BLUR_MODE = 22;
public static final int TYPE_APERTURE_STF_LEVEL = 32;
public static final int TYPE_APERTURE_STF_MODE = 31;
public static final int TYPE_AUTO_FOCUS_MODE = 8;
public static final int TYPE_BOL_BURST_DRIVE_SPEED = 40;
public static final int TYPE_BURST_DRIVE_SPEED = 41;
public static final int TYPE_CAMERA_GAIN = 18;
public static final int TYPE_CINEMA_TONE = 20;
public static final int TYPE_COLOR_MODE = 24;
public static final int TYPE_COLOR_SPACE = 17;
public static final int TYPE_DRIVE_MODE = 12;
public static final int TYPE_FACE_DETECTION_MODE = 1;
public static final int TYPE_FLASH_MODE = 3;
public static final int TYPE_FLASH_TYPE = 10;
public static final int TYPE_FOCUS_AREA_MODE = 7;
public static final int TYPE_FOCUS_MODE = 2;
public static final int TYPE_FOCUS_POINT = 0;
public static final int TYPE_ISO_AUTO_MAX = 36;
public static final int TYPE_ISO_AUTO_MIN = 37;
public static final int TYPE_ISO_AUTO_MIN_SHUT_SPEED_MODE = 34;
public static final int TYPE_ISO_AUTO_MIN_SHUT_SPEED_VALUE = 35;
public static final int TYPE_ISO_SENSITIVITY = 6;
public static final int TYPE_LONG_EXPOSURE_NR = 21;
public static final int TYPE_MAX_DIGITAL_ZOOM_MAGNIFICATION = 15;
public static final int TYPE_METERING_MODE = 5;
public static final int TYPE_METERING_MODE_POINT = 41;
public static final int TYPE_METERING_MODE_SPOT_SIZE = 40;
public static final int TYPE_MOTION_SHOT_MODE = 27;
public static final int TYPE_MOVIE_ANTI_HAND_BLUR_INFO = 29;
public static final int TYPE_MOVIE_ANTI_HAND_BLUR_MODE = 19;
public static final int TYPE_ND_FILTER = 23;
public static final int TYPE_PRO_COLOR_MODE = 25;
public static final int TYPE_RAW_REC_MODE = 39;
public static final int TYPE_RED_EYE_REDUCTION_MODE = 14;
public static final int TYPE_REMOTE_CONTROL_MODE = 13;
public static final int TYPE_SCENE_MODE = 9;
public static final int TYPE_SELF_TIMER = 11;
public static final int TYPE_SILENT_SHUTTER_MODE = 38;
public static final int TYPE_SLOW_SHUTTER_LIVEVIEW_MODE = 33;
public static final int TYPE_SOFT_SKIN_EFFECT = 16;
public static final int TYPE_TRACKING_FOCUS = 26;
void onChanged(int[] a0, android.hardware.Camera.Parameters a1, com.sony.scalar.hardware.CameraEx a2);
}
public static class PrvwMagChange {
public int magChangeCoordinates;
public int magChangeMagnification;
public int magChangeMagnificationLevel;
public boolean magChangeOnOff;
public PrvwMagChange() {}
}
public static interface FocusDriveListener {
void onChanged(com.sony.scalar.hardware.CameraEx.FocusPosition a0, com.sony.scalar.hardware.CameraEx a1);
}
public static class WideTele {
public int tele;
public int wide;
public WideTele() {}
}
public static interface AutoISOSensitivityListener {
void onChanged(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface EquipmentCallback {
public static final int DEVICE_AVAILABLE = 1;
public static final int DEVICE_STATUS_CHANGED = 2;
public static final int DEVICE_TYPE_EXTERNAL_FLASH = 3;
public static final int DEVICE_TYPE_INTERNAL_FLASH = 2;
public static final int DEVICE_TYPE_LENS = 1;
public static final int DEVICE_UNAVAILABLE = 0;
void onEquipmentChange(int a0, int a1, com.sony.scalar.hardware.CameraEx a2);
}
public static class ShutterSpeedInfo {
public int currentAvailableMax_d;
public int currentAvailableMax_n;
public int currentAvailableMin_d;
public int currentAvailableMin_n;
public int currentShutterSpeed_d;
public int currentShutterSpeed_n;
public ShutterSpeedInfo() {}
}
public static interface OpenCallback {
void onReopened(com.sony.scalar.hardware.CameraEx a0);
}
public static interface AutoSceneModeListener {
void onChanged(java.lang.String a0, com.sony.scalar.hardware.CameraEx a1);
}
public static class SupportZoom {
public boolean DMF;
public boolean zoom;
public SupportZoom() {}
}
public static class ReviewInfo {
public ReviewInfo() {}
}
public static interface FocusLightStateListener {
void onChanged(boolean a0, boolean a1, com.sony.scalar.hardware.CameraEx a2);
}
public static interface FlashEmittingListener {
void onFlash(boolean a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface ErrorCallback {
void onError(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface ExposureCompleteListener {
void onDone(int a0, com.sony.scalar.hardware.CameraEx.ExposureInfo a1, com.sony.scalar.hardware.CameraEx a2);
}
public static interface AutoCameraGainListener {
void onChanged(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface PreviewStartListener {
void onStart(com.sony.scalar.hardware.CameraEx a0);
}
public static class AnalizedData {
public AnalizedData() {}
}
public static interface FocalLengthChangeListener {
void onFocalLengthChanged(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static class SupportFocus {
public boolean autoFocus;
public boolean continuasAF;
public SupportFocus() {}
}
public static class ZoomInfo {
public int digitalMagnification;
public int digitalPosition;
public java.lang.String digitalZoomType;
public int opticalMagnification;
public int opticalPosition;
public boolean stopped;
public ZoomInfo() {}
}
public static class CustomWhiteBalanceInfo {
public int colorCompensation;
public int colorTemperature;
public boolean inRange;
public int lightBalance;
public CustomWhiteBalanceInfo() {}
}
public static interface TrackingFocusListener {
void onChanged(com.sony.scalar.hardware.CameraEx.TrackingFocusInfo a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface JpegListener {
void onPictureTaken(byte[] a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface AutoFocusStartListener {
void onStart(com.sony.scalar.hardware.CameraEx a0);
}
public static class FocusPosition {
public int currentPosition;
public int maxPosition;
public FocusPosition() {}
}
public static interface AutoFocusDoneListener {
public static final int STATUS_CLEAR = 0;
public static final int STATUS_CONTINUOUS = 4;
public static final int STATUS_LOCK = 1;
public static final int STATUS_LOCK_WARM = 2;
public static final int STATUS_LOCK_WARN = 2;
public static final int STATUS_WORKING = 3;
void onDone(int a0, int[] a1, com.sony.scalar.hardware.CameraEx a2);
}
public static class LensInfo {
public static final java.lang.String LENS_TYPE_A_MOUNT = "A-mount";
public static final java.lang.String LENS_TYPE_E_MOUNT = "E-mount";
public static final java.lang.String LENS_TYPE_OTHER = "other";
public static final java.lang.String PHASE_SHIFT_SENSOR_15POINT = "15Points";
public static final java.lang.String PHASE_SHIFT_SENSOR_OTHER = "other";
public static final java.lang.String PHASE_SHIFT_SENSOR_UNKNOWN = "Unknown";
public boolean FixedAperture;
public com.sony.scalar.hardware.CameraEx.WideTele FocalLength;
public long LensId;
public java.lang.String LensName;
public java.lang.String LensType;
public int LensVersion;
public com.sony.scalar.hardware.CameraEx.WideTele MaxFValue;
public com.sony.scalar.hardware.CameraEx.WideTele MinFValue;
public java.lang.String PhaseShiftSensor;
public LensInfo() {}
}
public static interface OnCaptureStatusListener {
public static final int REASON_CANCEL = 2;
public static final int REASON_NORMAL = 1;
void onEnd(int a0, int a1, com.sony.scalar.hardware.CameraEx a2);
void onStart(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface RecordingMediaChangeCallback {
void onRecordingMediaChange(com.sony.scalar.hardware.CameraEx a0);
}
public static interface ZoomChangeListener {
void onChanged(com.sony.scalar.hardware.CameraEx.ZoomInfo a0, com.sony.scalar.hardware.CameraEx a1);
}
public static class ExposureInfo {
public int FNo;
public int IsoSpeedRate;
public int ShutterSpeedDeanom;
public int ShutterSpeedNumber;
public ExposureInfo() {}
}
public static interface SteadyRecognitionListener {
public static final java.lang.String STEADY_RECOGNITION_INVALID = "invalid";
public static final java.lang.String STEADY_RECOGNITION_NONE = "none";
public static final java.lang.String STEADY_RECOGNITION_TRIPOD = "tripod";
public static final java.lang.String STEADY_RECOGNITION_WALKING = "walking";
void onChanged(java.lang.String a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface AutoApscModeListener {
void onChanged(java.lang.String a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface ProgramLineRangeOverListener {
public static final int MSG_TYPE_AERANGE = 1;
public static final int MSG_TYPE_AERANGE_BIT_AE = 1;
public static final int MSG_TYPE_AERANGE_BIT_IRIS = 4;
public static final int MSG_TYPE_AERANGE_BIT_SHUT = 2;
public static final int MSG_TYPE_EVRANGE = 2;
public static final int MSG_TYPE_METERINGRANGE = 3;
void onAERange(boolean a0, boolean a1, boolean a2, com.sony.scalar.hardware.CameraEx a3);
void onEVRange(int a0, com.sony.scalar.hardware.CameraEx a1);
void onMeteringRange(boolean a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface MotionShotResultListener {
void onCompleted(boolean a0, com.sony.scalar.hardware.CameraEx a1);
}
public static class StoreImageInfo {
public int CaptureDateDay;
public int CaptureDateGMTDiff;
public int CaptureDateHour;
public int CaptureDateMinute;
public int CaptureDateMonth;
public int CaptureDateSecond;
public int CaptureDateYear;
public java.lang.String DirectoryName;
public int DirectoryNo;
public java.lang.String FileName;
public int FileNo;
public int MediaId;
public StoreImageInfo() {}
}
public static interface PowerZoomListener {
public static final int STATUS_AVAILABLE = 1;
public static final int STATUS_INAPPLICABLE = 3;
public static final int STATUS_UNAVAILABLE = 2;
void onChanged(int a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface ApertureChangeListener {
void onApertureChange(com.sony.scalar.hardware.CameraEx.ApertureInfo a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface PreviewMagnificationListener {
void onChanged(boolean a0, int a1, int a2, android.util.Pair a3, com.sony.scalar.hardware.CameraEx a4);
void onInfoUpdated(boolean a0, android.util.Pair a1, com.sony.scalar.hardware.CameraEx a2);
}
public static interface ApertureStfFNumberListener {
void onChanged(int a0, int a1, com.sony.scalar.hardware.CameraEx a2);
}
public static interface MotionRecognitionListener {
public static final java.lang.String MOTION_RECOGNITION_BRIGHT = "bright";
public static final java.lang.String MOTION_RECOGNITION_DARK = "dark";
public static final java.lang.String MOTION_RECOGNITION_INVALID = "invalid";
public static final java.lang.String MOTION_RECOGNITION_NONE = "none";
public static final java.lang.String MOTION_RECOGNITION_NORMAL = "normal";
void onChanged(java.lang.String a0, com.sony.scalar.hardware.CameraEx a1);
}
public static interface StoreImageCompleteListener {
void onDone(int a0, com.sony.scalar.hardware.CameraEx.StoreImageInfo a1, com.sony.scalar.hardware.CameraEx a2);
}
public static class TrackingFocusInfo {
public static final java.lang.String DETECTED = "detected";
public static final java.lang.String OFF = "off";
public static final java.lang.String SCANNING = "scanning";
public static final java.lang.String TRACK_OFF = "track_off";
public static final java.lang.String TRACK_ON = "track_on";
public java.lang.String face;
public java.lang.String object;
public java.lang.String state;
public TrackingFocusInfo() {}
}
public static class AutoPictureReviewControl {
public static final int PICTURE_REVIEW_TYPE_10 = 2;
public static final int PICTURE_REVIEW_TYPE_INVALID = -1;
public static final int PICTURE_REVIEW_TYPE_SINGLE = 0;
public AutoPictureReviewControl() {}
public  void cancelAutoPictureReview() { throw new RuntimeException(); }
public  int[] getPictureReviewSupportedTimes() { throw new RuntimeException(); }
public  int getPictureReviewTime() { throw new RuntimeException(); }
public  int getReviewType() { throw new RuntimeException(); }
public  void handleMessage(android.os.Message a0) { throw new RuntimeException(); }
public  void setPictureReviewInfoHist(boolean a0) { throw new RuntimeException(); }
public  void setPictureReviewInfoListener(com.sony.scalar.hardware.CameraEx.PictureReviewInfoListener a0) { throw new RuntimeException(); }
public  void setPictureReviewStartListener(com.sony.scalar.hardware.CameraEx.PictureReviewStartListener a0) { throw new RuntimeException(); }
public  void setPictureReviewTime(int a0) { throw new RuntimeException(); }
}
}
