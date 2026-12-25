package android.webkit;

import android.content.Context;
import android.os.Build;

/** How a WebView loads and shows. Everything is remembered; what matters to a text without scripts is also done. */
public class WebSettings {
    public enum LayoutAlgorithm { NORMAL, SINGLE_COLUMN, NARROW_COLUMNS, TEXT_AUTOSIZING }
    public enum PluginState { ON, ON_DEMAND, OFF }
    public enum RenderPriority { NORMAL, HIGH, LOW }
    public enum ZoomDensity { FAR, MEDIUM, CLOSE }
    public enum TextSize { SMALLEST, SMALLER, NORMAL, LARGER, LARGEST }
    public static final int LOAD_DEFAULT = -1, LOAD_NORMAL = 0, LOAD_CACHE_ELSE_NETWORK = 1, LOAD_NO_CACHE = 2, LOAD_CACHE_ONLY = 3, MIXED_CONTENT_ALWAYS_ALLOW = 0, MIXED_CONTENT_NEVER_ALLOW = 1, MIXED_CONTENT_COMPATIBILITY_MODE = 2, FORCE_DARK_OFF = 0, FORCE_DARK_AUTO = 1, FORCE_DARK_ON = 2;
    private static final int[] ZOOMS = {50, 75, 100, 150, 200};

    private final WebView view;
    private String agent = getDefaultUserAgent(null);
    private int textZoom = 100, defaultFontSize = 16;
    private boolean supportZoom = true, smooth, windows, darkening;
    private boolean builtInZoomControls, displayZoomControls = true, allowFileAccess, allowContentAccess = true, loadWithOverviewMode, saveFormData = true, savePassword, lightTouchEnabled, useWideViewPort, mediaPlaybackRequiresUserGesture = true, loadsImagesAutomatically = true, blockNetworkImage, blockNetworkLoads, javaScriptEnabled, allowUniversalAccessFromFileURLs, allowFileAccessFromFileURLs, databaseEnabled, domStorageEnabled, javaScriptCanOpenWindowsAutomatically, offscreenPreRaster, safeBrowsingEnabled = true;
    private int minimumFontSize = 8, minimumLogicalFontSize = 8, defaultFixedFontSize = 13, cacheMode = LOAD_DEFAULT, mixedContentMode = MIXED_CONTENT_NEVER_ALLOW, forceDark = FORCE_DARK_AUTO, disabledActionModeMenuItems = 0;
    private String standardFontFamily = "sans-serif", fixedFontFamily = "monospace", sansSerifFontFamily = "sans-serif", serifFontFamily = "sans-serif", cursiveFontFamily = "cursive", fantasyFontFamily = "fantasy", databasePath = "", defaultTextEncodingName = "UTF-8";
    private LayoutAlgorithm layoutAlgorithm = LayoutAlgorithm.NARROW_COLUMNS;
    private PluginState pluginState = PluginState.OFF;
    private ZoomDensity defaultZoom = ZoomDensity.MEDIUM;

    public void setBuiltInZoomControls(boolean v) { builtInZoomControls = v; }
    public boolean getBuiltInZoomControls() { return builtInZoomControls; }
    public void setDisplayZoomControls(boolean v) { displayZoomControls = v; }
    public boolean getDisplayZoomControls() { return displayZoomControls; }
    public void setAllowFileAccess(boolean v) { allowFileAccess = v; }
    public boolean getAllowFileAccess() { return allowFileAccess; }
    public void setAllowContentAccess(boolean v) { allowContentAccess = v; }
    public boolean getAllowContentAccess() { return allowContentAccess; }
    public void setLoadWithOverviewMode(boolean v) { loadWithOverviewMode = v; }
    public boolean getLoadWithOverviewMode() { return loadWithOverviewMode; }
    public void setSaveFormData(boolean v) { saveFormData = v; }
    public boolean getSaveFormData() { return saveFormData; }
    public void setSavePassword(boolean v) { savePassword = v; }
    public boolean getSavePassword() { return savePassword; }
    public void setLightTouchEnabled(boolean v) { lightTouchEnabled = v; }
    public boolean getLightTouchEnabled() { return lightTouchEnabled; }
    public void setUseWideViewPort(boolean v) { useWideViewPort = v; }
    public boolean getUseWideViewPort() { return useWideViewPort; }
    public void setMediaPlaybackRequiresUserGesture(boolean v) { mediaPlaybackRequiresUserGesture = v; }
    public boolean getMediaPlaybackRequiresUserGesture() { return mediaPlaybackRequiresUserGesture; }
    public void setLoadsImagesAutomatically(boolean v) { loadsImagesAutomatically = v; }
    public boolean getLoadsImagesAutomatically() { return loadsImagesAutomatically; }
    public void setBlockNetworkImage(boolean v) { blockNetworkImage = v; }
    public boolean getBlockNetworkImage() { return blockNetworkImage; }
    public void setBlockNetworkLoads(boolean v) { blockNetworkLoads = v; }
    public boolean getBlockNetworkLoads() { return blockNetworkLoads; }
    public void setJavaScriptEnabled(boolean v) { javaScriptEnabled = v; }
    public boolean getJavaScriptEnabled() { return javaScriptEnabled; }
    public void setAllowUniversalAccessFromFileURLs(boolean v) { allowUniversalAccessFromFileURLs = v; }
    public boolean getAllowUniversalAccessFromFileURLs() { return allowUniversalAccessFromFileURLs; }
    public void setAllowFileAccessFromFileURLs(boolean v) { allowFileAccessFromFileURLs = v; }
    public boolean getAllowFileAccessFromFileURLs() { return allowFileAccessFromFileURLs; }
    public void setDatabaseEnabled(boolean v) { databaseEnabled = v; }
    public boolean getDatabaseEnabled() { return databaseEnabled; }
    public void setDomStorageEnabled(boolean v) { domStorageEnabled = v; }
    public boolean getDomStorageEnabled() { return domStorageEnabled; }
    public void setJavaScriptCanOpenWindowsAutomatically(boolean v) { javaScriptCanOpenWindowsAutomatically = v; }
    public boolean getJavaScriptCanOpenWindowsAutomatically() { return javaScriptCanOpenWindowsAutomatically; }
    public void setOffscreenPreRaster(boolean v) { offscreenPreRaster = v; }
    public boolean getOffscreenPreRaster() { return offscreenPreRaster; }
    public void setSafeBrowsingEnabled(boolean v) { safeBrowsingEnabled = v; }
    public boolean getSafeBrowsingEnabled() { return safeBrowsingEnabled; }
    public void setMinimumFontSize(int v) { minimumFontSize = v; }
    public int getMinimumFontSize() { return minimumFontSize; }
    public void setMinimumLogicalFontSize(int v) { minimumLogicalFontSize = v; }
    public int getMinimumLogicalFontSize() { return minimumLogicalFontSize; }
    public void setDefaultFixedFontSize(int v) { defaultFixedFontSize = v; }
    public int getDefaultFixedFontSize() { return defaultFixedFontSize; }
    public void setCacheMode(int v) { cacheMode = v; }
    public int getCacheMode() { return cacheMode; }
    public void setMixedContentMode(int v) { mixedContentMode = v; }
    public int getMixedContentMode() { return mixedContentMode; }
    public void setForceDark(int v) { forceDark = v; }
    public int getForceDark() { return forceDark; }
    public void setDisabledActionModeMenuItems(int v) { disabledActionModeMenuItems = v; }
    public int getDisabledActionModeMenuItems() { return disabledActionModeMenuItems; }
    public void setStandardFontFamily(String v) { standardFontFamily = v; }
    public String getStandardFontFamily() { return standardFontFamily; }
    public void setFixedFontFamily(String v) { fixedFontFamily = v; }
    public String getFixedFontFamily() { return fixedFontFamily; }
    public void setSansSerifFontFamily(String v) { sansSerifFontFamily = v; }
    public String getSansSerifFontFamily() { return sansSerifFontFamily; }
    public void setSerifFontFamily(String v) { serifFontFamily = v; }
    public String getSerifFontFamily() { return serifFontFamily; }
    public void setCursiveFontFamily(String v) { cursiveFontFamily = v; }
    public String getCursiveFontFamily() { return cursiveFontFamily; }
    public void setFantasyFontFamily(String v) { fantasyFontFamily = v; }
    public String getFantasyFontFamily() { return fantasyFontFamily; }
    public void setDatabasePath(String v) { databasePath = v; }
    public String getDatabasePath() { return databasePath; }
    public void setDefaultTextEncodingName(String v) { defaultTextEncodingName = v; }
    public String getDefaultTextEncodingName() { return defaultTextEncodingName; }
    public void setLayoutAlgorithm(LayoutAlgorithm v) { layoutAlgorithm = v; }
    public LayoutAlgorithm getLayoutAlgorithm() { return layoutAlgorithm; }
    public void setPluginState(PluginState v) { pluginState = v; }
    public PluginState getPluginState() { return pluginState; }
    public void setDefaultZoom(ZoomDensity v) { defaultZoom = v; }
    public ZoomDensity getDefaultZoom() { return defaultZoom; }

    WebSettings(WebView v) { view = v; allowFileAccess = v.getContext().getApplicationInfo().targetSdkVersion < Build.VERSION_CODES.R; }
    public static String getDefaultUserAgent(Context c) { return "Mozilla/5.0 (Linux; Android " + Build.VERSION.RELEASE + "; " + Build.MODEL + " Build/" + Build.ID + "; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36"; }
    public void setUserAgentString(String s) { agent = s == null || s.isEmpty() ? getDefaultUserAgent(null) : s; }
    public String getUserAgentString() { return agent; }
    public void setTextZoom(int percent) { textZoom = Math.max(1, percent); view.looks(); }
    public int getTextZoom() { return textZoom; }
    public void setTextSize(TextSize s) { setTextZoom(ZOOMS[s.ordinal()]); }
    public TextSize getTextSize() { int best = 0; for (int i = 1; i < ZOOMS.length; i++) if (Math.abs(ZOOMS[i] - textZoom) < Math.abs(ZOOMS[best] - textZoom)) best = i; return TextSize.values()[best]; }
    public void setDefaultFontSize(int s) { defaultFontSize = Math.min(72, Math.max(1, s)); view.looks(); }
    public int getDefaultFontSize() { return defaultFontSize; }
    /** The size of normal text in dp. */
    float size() { return Math.max(minimumFontSize, defaultFontSize * textZoom / 100f); }
    public void setSupportZoom(boolean v) { supportZoom = v; }
    public boolean supportZoom() { return supportZoom; }
    public void setEnableSmoothTransition(boolean v) { smooth = v; }
    public boolean enableSmoothTransition() { return smooth; }
    public void setSupportMultipleWindows(boolean v) { windows = v; }
    public boolean supportMultipleWindows() { return windows; }
    public void setAlgorithmicDarkeningAllowed(boolean v) { darkening = v; }
    public boolean isAlgorithmicDarkeningAllowed() { return darkening; }
    public void setGeolocationEnabled(boolean v) { }
    public void setGeolocationDatabasePath(String s) { }
    public void setNeedInitialFocus(boolean v) { }
    public void setRenderPriority(RenderPriority p) { }
    /** Gone from Android, but old apps call them. */
    public void setAppCacheEnabled(boolean v) { }
    public void setAppCachePath(String s) { }
    public void setAppCacheMaxSize(long n) { }
}
