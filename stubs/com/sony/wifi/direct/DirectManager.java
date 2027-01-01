package com.sony.wifi.direct;
public class DirectManager {
public static final java.lang.String AUTO_CONNECT_START_ACTION = "com.sony.wifi.direct.AUTO_CONNECT_START_ACTION";
public static final java.lang.String DEVICE_FOUND_ACTION = "com.sony.wifi.direct.DEVICE_FOUND_ACTION";
public static final java.lang.String DIRECT_DETAILED_STATE_CHANGED_ACTION = "com.sony.wifi.direct.DIRECT_DETAILED_STATE_CHANGED_ACTION";
public static final int DIRECT_DETAILED_STATE_CONNECTING = 10;
public static final int DIRECT_DETAILED_STATE_DISABLED = 6;
public static final int DIRECT_DETAILED_STATE_FINDING = 8;
public static final int DIRECT_DETAILED_STATE_IDLE = 7;
public static final int DIRECT_DETAILED_STATE_INVITING = 12;
public static final int DIRECT_DETAILED_STATE_LISTENING = 9;
public static final int DIRECT_DETAILED_STATE_UNKNOWN = 13;
public static final int DIRECT_DETAILED_STATE_WPS = 11;
public static final java.lang.String DIRECT_STATE_CHANGED_ACTION = "com.sony.wifi.direct.DIRECT_STATE_CHANGED_ACTION";
public static final int DIRECT_STATE_DISABLED = 1;
public static final int DIRECT_STATE_DISABLING = 0;
public static final int DIRECT_STATE_ENABLED = 4;
public static final int DIRECT_STATE_ENABLING = 3;
public static final int DIRECT_STATE_UNKNOWN = -1;
public static final java.lang.String EXTRA_DIRECT_CONFIG = "direct_config";
public static final java.lang.String EXTRA_DIRECT_DETAILED_STATE = "direct_detailed_state";
public static final java.lang.String EXTRA_DIRECT_OPERATION_MODE = "direct_operate_mode";
public static final java.lang.String EXTRA_DIRECT_STATE = "direct_state";
public static final java.lang.String EXTRA_ERROR_CODE = "error_code";
public static final java.lang.String EXTRA_P2P_DEVICE = "p2p_device";
public static final java.lang.String EXTRA_P2P_DEV_ADDR = "p2p_dev_addr";
public static final java.lang.String EXTRA_PREVIOUS_DIRECT_DETAILED_STATE = "previous_direct_detailed_state";
public static final java.lang.String EXTRA_PREVIOUS_DIRECT_STATE = "previous_direct_state";
public static final java.lang.String EXTRA_SERVICE_DISCOVERY_INFO = "p2p_serv_disc_info";
public static final java.lang.String EXTRA_STA_ADDR = "sta_addr";
public static final java.lang.String GO_NEG_REQUEST_ACTION = "com.sony.wifi.direct.GO_NEG_REQUEST_ACTION";
public static final java.lang.String GROUP_CREATE_FAILURE_ACTION = "com.sony.wifi.direct.GROUP_CREATE_FAILURE_ACTION";
public static final java.lang.String GROUP_CREATE_SUCCESS_ACTION = "com.sony.wifi.direct.GROUP_CREATE_SUCCESS_ACTION";
public static final java.lang.String GROUP_TERMINATE_ACTION = "com.sony.wifi.direct.GROUP_TERMINATE_ACTION";
public static final java.lang.String INVITATION_REQUEST_ACTION = "com.sony.wifi.direct.INVITATION_REQUEST_ACTION";
public static final java.lang.String INVITE_FAILURE_ACTION = "com.sony.wifi.direct.INVITE_FAILURE_ACTION";
public static final java.lang.String INVITE_SUCCESS_ACTION = "com.sony.wifi.direct.INVITE_SUCCESS_ACTION";
public static final int MINIMUM_RSSI = -2147483648;
public static final int PERSISTENT_GO = -2;
public static final java.lang.String PROVISIONING_REQUEST_ACTION = "com.sony.wifi.direct.PROVISIONING_REQUEST_ACTION";
public static final java.lang.String RECONNECT_ACTION = "com.sony.wifi.direct.RECONNECT_ACTION";
public static final java.lang.String SERVICE_DISCOVERY_RESPONSE_ACTION = "com.sony.wifi.direct.SERVICE_DISCOVERY_RESPONSE_ACTION";
public static final java.lang.String STA_CONNECTED_ACTION = "com.sony.wifi.direct.STA_CONNECTED_ACTION";
public static final java.lang.String STA_DISCONNECTED_ACTION = "com.sony.wifi.direct.STA_DISCONNECTED_ACTION";
public static final java.lang.String STA_REJECTED_ACTION = "com.sony.wifi.direct.STA_REJECTED_ACTION";
public static final int TEMPORARY_GO = -1;
public static final java.lang.String WIFI_DIRECT_SERVICE = "wifi-direct";
public static final java.lang.String WPS_REG_FAILURE_ACTION = "com.sony.wifi.direct.WPS_REG_FAILURE_ACTION";
public static final java.lang.String WPS_REG_SUCCESS_ACTION = "com.sony.wifi.direct.WPS_REG_SUCCESS_ACTION";
public  boolean addToAcl(java.lang.String a0, java.lang.String a1) { throw new RuntimeException(); }
public  boolean cancel() { throw new RuntimeException(); }
public  boolean clearAcl() { throw new RuntimeException(); }
public  boolean clearServDiscReq() { throw new RuntimeException(); }
public  boolean clearServDiscResp() { throw new RuntimeException(); }
public  boolean connect() { throw new RuntimeException(); }
public  boolean connect(java.lang.String a0) { throw new RuntimeException(); }
public  boolean connect(java.lang.String a0, java.lang.String a1, boolean a2) { throw new RuntimeException(); }
public  java.lang.String createWpsPin(boolean a0) { throw new RuntimeException(); }
public  boolean find(int a0) { throw new RuntimeException(); }
public  java.util.Map getAcl() { throw new RuntimeException(); }
public  java.util.List getConfigurations() { throw new RuntimeException(); }
public  com.sony.wifi.direct.DirectConfiguration getCurrentConfiguration() { throw new RuntimeException(); }
public  java.util.List getDeviceList() { throw new RuntimeException(); }
public  int getDirectDetailedState() { throw new RuntimeException(); }
public  java.lang.String getDirectDetailedStateStr(int a0) { throw new RuntimeException(); }
public  int getDirectState() { throw new RuntimeException(); }
public  java.lang.String getDirectStateStr(int a0) { throw new RuntimeException(); }
public  int getRssiThreshold() { throw new RuntimeException(); }
public  java.util.List getServDiscReq() { throw new RuntimeException(); }
public  java.util.List getStationList() { throw new RuntimeException(); }
public  boolean invite(java.lang.String a0) { throw new RuntimeException(); }
public  boolean isAclEnabled() { throw new RuntimeException(); }
public  boolean isAutoAcceptEnabled(int a0) { throw new RuntimeException(); }
public  boolean isDirectEnabled() { throw new RuntimeException(); }
public  boolean isValidWpsPin(java.lang.String a0) { throw new RuntimeException(); }
public  boolean listen() { throw new RuntimeException(); }
public  boolean removeFromAcl(java.lang.String a0) { throw new RuntimeException(); }
public  boolean removeGroup() { throw new RuntimeException(); }
public  boolean removeNetwork(int a0) { throw new RuntimeException(); }
public  boolean saveConfiguration() { throw new RuntimeException(); }
public  boolean setAclEnabled(boolean a0) { throw new RuntimeException(); }
public  boolean setAutoAcceptEnabled(int a0, boolean a1) { throw new RuntimeException(); }
public  boolean setDeviceName(java.lang.String a0) { throw new RuntimeException(); }
public  boolean setDirectEnabled(boolean a0) { throw new RuntimeException(); }
public  boolean setInternalSettings(java.lang.String a0, int a1) { throw new RuntimeException(); }
public  boolean setModelName(java.lang.String a0) { throw new RuntimeException(); }
public  boolean setRssiThreshold(int a0) { throw new RuntimeException(); }
public  boolean setSsidPostfix(java.lang.String a0) { throw new RuntimeException(); }
public  boolean setUuid(java.lang.String a0) { throw new RuntimeException(); }
public  boolean startGo(int a0) { throw new RuntimeException(); }
public  boolean startWpsPbc(java.lang.String a0) { throw new RuntimeException(); }
public  boolean startWpsPin(java.lang.String a0) { throw new RuntimeException(); }
}
