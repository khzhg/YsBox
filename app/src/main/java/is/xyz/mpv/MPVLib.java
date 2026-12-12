package is.xyz.mpv;

import android.content.Context;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;

import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class MPVLib {

    private static final String TAG = "mpv";
    private static final String[] LOAD_ORDER = {
            "c++_shared",
            "mvutil",
            "mwresample",
            "mwscale",
            "mvcodec",
            "mvformat",
            "mvfilter",
            "mvdevice",
            "mpv",
            "player"
    };

    private static final List<EventObserver> OBSERVERS = new ArrayList<>();
    private static final List<LogObserver> LOG_OBSERVERS = new ArrayList<>();
    private static boolean loaded;
    private static Throwable loadError;
    private static String loadedAbi;
    private static Boolean bundledVulkanEnabled;
    private static Boolean deviceVulkan13Capable;
    // 重建 cooldown 设为 0：native destroy() 触发的 MPV_EVENT_SHUTDOWN 已由
    // awaitContextShutdown() 同步等待完成，无需再在调用线程 sleep 350ms。
    // 原来每次换线路都 sleep 350ms（日志 "Waiting 349ms..."），是主线程卡顿、
    // 一直转圈待机的直接原因。
    private static final long CONTEXT_RECREATE_COOLDOWN_MS = 0;
    private static final long CONTEXT_SHUTDOWN_TIMEOUT_MS = 2000;
    private static long lastContextDestroyedAtMs;
    private static boolean contextCreationAttempted;
    private static boolean contextCreated;
    private static boolean contextDestroying;

    private MPVLib() {
    }



    public static synchronized boolean ensureLoaded(Context context) {
        if (loaded) return true;
        if (loadError != null) {
            com.fongmi.android.tv.player.NativeLibraryDiagnostics.failure("mpv-bundle", loadError);
            return false;
        }
        String loadingLibrary = "mpv-bundle";
        try {
            // 仅使用 APK 内置 assets/mpv-libs/<abi>/*.so，解压到私有目录后加载。
            File dir = extractBundledLibs(context, null);
            if (dir == null || !hasAllLibraries(dir)) {
                throw new UnsatisfiedLinkError("Bundled MPV native libraries unavailable. supported="
                        + String.join(",", Build.SUPPORTED_ABIS));
            }
            String abi = dir.getName();
            for (String lib : LOAD_ORDER) {
                loadingLibrary = System.mapLibraryName(lib);
                System.load(new File(dir, loadingLibrary).getAbsolutePath());
            }
            Log.i(TAG, "Loaded MPV native libs from " + dir);
            loadedAbi = abi;
            loaded = true;
            com.fongmi.android.tv.player.NativeLibraryDiagnostics.request();
            return true;
        } catch (Throwable e) {
            loadError = e;
            com.fongmi.android.tv.player.NativeLibraryDiagnostics.failure(loadingLibrary, e);
            Log.e(TAG, "Unable to load bundled MPV native libraries", e);
            return false;
        }
    }

    public static synchronized Throwable getLoadError() {
        return loadError;
    }

    public static synchronized String getLoadedAbi() {
        return loadedAbi;
    }

    public static synchronized boolean isBundledVulkanEnabled(Context context) {
        if (bundledVulkanEnabled != null) return bundledVulkanEnabled;
        try {
            String abi = loadedAbi;
            if (abi == null) {
                File extracted = extractBundledLibs(context, null);
                abi = extracted == null ? null : extracted.getName();
            }
            bundledVulkanEnabled = abi != null && hasBundledFeature(context, abi, "vulkan");
        } catch (Throwable e) {
            bundledVulkanEnabled = false;
            Log.w(TAG, "Unable to detect custom MPV Vulkan support", e);
        }
        return bundledVulkanEnabled;
    }

    public static synchronized boolean isDeviceVulkan13Capable(Context context) {
        if (deviceVulkan13Capable != null) return deviceVulkan13Capable;
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                deviceVulkan13Capable = false;
                return false;
            }
            PackageManager pm = context.getApplicationContext().getPackageManager();
            int glesVersion = 0;
            FeatureInfo[] features = pm.getSystemAvailableFeatures();
            if (features != null) {
                for (FeatureInfo feature : features) {
                    if (feature != null && feature.name == null) {
                        glesVersion = feature.reqGlEsVersion;
                        break;
                    }
                }
            }
            if (glesVersion < 0x00030001) {
                deviceVulkan13Capable = false;
                return false;
            }
            deviceVulkan13Capable = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x00403000);
        } catch (Throwable e) {
            deviceVulkan13Capable = false;
            Log.w(TAG, "Unable to detect device Vulkan support", e);
        }
        return deviceVulkan13Capable;
    }

    public static boolean isVulkanRendererAvailable(Context context) {
        return isBundledVulkanEnabled(context) && isDeviceVulkan13Capable(context);
    }


    /** 定制 so 目录里 LOAD_ORDER 的 so 是否全部存在且非空。 */
    /** 将 APK assets/mpv-libs/<abi>/*.so 解压到 getFilesDir()/mpv-libs/<abi>/ 并返回该目录。 */
    private static File extractBundledLibs(Context context, String preferredAbi) {
        if (context == null) return null;
        File root = new File(context.getFilesDir(), "mpv-libs");
        List<String> candidates = new ArrayList<>();
        if (preferredAbi != null) candidates.add(preferredAbi);
        for (String abi : Build.SUPPORTED_ABIS) if (!candidates.contains(abi)) candidates.add(abi);
        for (String abi : candidates) {
            File dir = new File(root, abi);
            // 已解压且完整则直接复用
            if (dir.isDirectory() && hasAllLibraries(dir)) return dir;
            if (!dir.isDirectory() && !dir.mkdirs()) continue;
            boolean ok = true;
            for (String lib : LOAD_ORDER) {
                String name = System.mapLibraryName(lib);
                File out = new File(dir, name);
                if (out.isFile() && out.length() > 0) continue;
                try (InputStream in = context.getAssets().open("mpv-libs/" + abi + "/" + name)) {
                    copyStream(in, out);
                } catch (IOException e) {
                    Log.w(TAG, "Bundled asset missing: mpv-libs/" + abi + "/" + name);
                    ok = false;
                    break;
                }
            }
            if (ok && hasAllLibraries(dir)) {
                Log.i(TAG, "Extracted bundled MPV libs to " + dir);
                return dir;
            }
        }
        return null;
    }

    private static void copyStream(InputStream in, File out) throws IOException {
        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            fos.flush();
        }
    }

    private static boolean hasAllLibraries(File dir) {
        for (String lib : LOAD_ORDER) {
            File so = new File(dir, System.mapLibraryName(lib));
            if (!so.isFile() || so.length() <= 0) return false;
        }
        return true;
    }

    /** 从外部定制 libmpv.so 文件里探测是否含某 feature 字符串（替代原 assets 探测）。 */
    private static boolean hasBundledFeature(Context context, String abi, String feature) throws IOException {
        File root = context == null ? null : new File(context.getFilesDir(), "mpv-libs");
        File so = root == null ? null : new File(new File(root, abi), System.mapLibraryName("mpv"));
        if (so == null) return false;
        if (!so.isFile()) return false;
        try (InputStream in = new FileInputStream(so); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            long limit = 32L * 1024 * 1024;
            while ((read = in.read(buffer)) != -1 && out.size() < limit) out.write(buffer, 0, read);
            String text = out.toString(StandardCharsets.ISO_8859_1.name());
            int start = text.indexOf("List of enabled features:");
            if (start < 0) return text.contains(feature);
            int end = text.indexOf('\0', start);
            String features = text.substring(start, end > start ? end : Math.min(text.length(), start + 2048));
            for (String token : features.split("\\s+")) if (feature.equals(token)) return true;
            return false;
        }
    }

    public static native void create(Context appctx);

    public static native void init();

    public static native int destroy();

    public static synchronized boolean tryCreate(Context appctx) {
        awaitContextShutdown();
        if (contextCreationAttempted) {
            Log.w(TAG, "Ignore duplicate MPV context creation");
            return false;
        }
        long elapsed = SystemClock.elapsedRealtime() - lastContextDestroyedAtMs;
        if (lastContextDestroyedAtMs > 0 && elapsed < CONTEXT_RECREATE_COOLDOWN_MS) {
            long waitMs = CONTEXT_RECREATE_COOLDOWN_MS - elapsed;
            Log.i(TAG, "Waiting " + waitMs + "ms for previous MPV/HWUI teardown");
            SystemClock.sleep(waitMs);
        }
        contextCreationAttempted = true;
        create(appctx);
        contextCreated = true;
        return true;
    }

    private static void awaitContextShutdown() {
        if (!contextDestroying) return;
        long deadline = SystemClock.elapsedRealtime() + CONTEXT_SHUTDOWN_TIMEOUT_MS;
        while (contextDestroying) {
            long remaining = deadline - SystemClock.elapsedRealtime();
            if (remaining <= 0) {
                Log.w(TAG, "Timed out waiting for previous MPV context shutdown");
                contextDestroying = false;
                break;
            }
            try {
                MPVLib.class.wait(Math.min(remaining, 100));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for MPV shutdown", e);
            }
        }
    }

    public static synchronized void destroyCreatedContext() {
        if (!contextCreated) return;
        try {
            int result = destroy();
            // The native no-event-thread path can deliver MPV_EVENT_SHUTDOWN
            // synchronously from destroy(). In that case event() already
            // cleared contextCreated/contextDestroying before this call
            // returns, so do not reintroduce a phantom pending shutdown.
            contextDestroying = result >= MpvError.MPV_ERROR_SUCCESS && contextCreated;
            if (result < MpvError.MPV_ERROR_SUCCESS) {
                Log.w(TAG, "MPV context destroy failed: " + result);
            }
        } finally {
            contextCreated = false;
            contextCreationAttempted = false;
            if (!contextDestroying) lastContextDestroyedAtMs = SystemClock.elapsedRealtime();
        }
    }

    public static native void attachSurface(Surface surface);

    public static native void replaceSurface(Surface surface);

    public static native void detachSurface();

    public static native void attachOsdSurface(Surface surface);

    public static native void replaceOsdSurface(Surface surface);

    public static native void detachOsdSurface();

    public static native int enqueueOsdSurface(long requestId, Surface surface);

    public static native int command(String[] cmd);

    public static native int enqueueCommand(long requestId, String[] cmd);

    public static native int setOptionString(String name, String value);

    public static native Bitmap grabThumbnail(int dimension);

    public static native Integer getPropertyInt(String property);

    public static native int setPropertyInt(String property, int value);

    public static native Double getPropertyDouble(String property);

    public static native int setPropertyDouble(String property, double value);

    public static native Boolean getPropertyBoolean(String property);

    public static native int setPropertyBoolean(String property, boolean value);

    public static native String getPropertyString(String property);

    public static native int setPropertyString(String property, String value);

    public static native byte[] getPropertyByteArray(String property);

    public static native void dumpTrackList();

    public static native int observeProperty(String property, int format);

    public static void addObserver(EventObserver observer) {
        synchronized (OBSERVERS) {
            OBSERVERS.add(observer);
        }
    }

    public static void removeObserver(EventObserver observer) {
        synchronized (OBSERVERS) {
            OBSERVERS.remove(observer);
        }
    }

    public static void eventProperty(String property, long value) {
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.eventProperty(property, value);
        }
    }

    public static void eventProperty(String property, boolean value) {
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.eventProperty(property, value);
        }
    }

    public static void eventProperty(String property, double value) {
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.eventProperty(property, value);
        }
    }

    public static void eventProperty(String property, String value) {
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.eventProperty(property, value);
        }
    }

    public static void eventProperty(String property) {
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.eventProperty(property);
        }
    }

    public static void eventPropertyNode(String property, String json) {
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.eventPropertyNode(property, json);
        }
    }

    public static void event(int eventId) {
        if (eventId == MpvEvent.MPV_EVENT_SHUTDOWN) {
            synchronized (MPVLib.class) {
                contextDestroying = false;
                contextCreated = false;
                contextCreationAttempted = false;
                lastContextDestroyedAtMs = SystemClock.elapsedRealtime();
                MPVLib.class.notifyAll();
            }
        }
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.event(eventId);
        }
    }

    public static void eventCommandReply(long requestId, int error) {
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.eventCommandReply(requestId, error);
        }
    }

    public static void eventEndFile(int reason, int error, String errorText) {
        endFile(reason, error, errorText);
    }

    public static void endFile(int reason, int error, String errorText) {
        synchronized (OBSERVERS) {
            for (EventObserver observer : OBSERVERS) observer.endFile(reason, error, errorText);
        }
    }

    public static void addLogObserver(LogObserver observer) {
        synchronized (LOG_OBSERVERS) {
            LOG_OBSERVERS.add(observer);
        }
    }

    public static void removeLogObserver(LogObserver observer) {
        synchronized (LOG_OBSERVERS) {
            LOG_OBSERVERS.remove(observer);
        }
    }

    public static void logMessage(String prefix, int level, String text) {
        synchronized (LOG_OBSERVERS) {
            for (LogObserver observer : LOG_OBSERVERS) observer.logMessage(prefix, level, text);
        }
    }

    public interface EventObserver {
        default void eventPropertyNode(String property, String json) {
        }

        void eventProperty(String property);

        void eventProperty(String property, long value);

        void eventProperty(String property, boolean value);

        void eventProperty(String property, String value);

        void eventProperty(String property, double value);

        void event(int eventId);

        default void eventCommandReply(long requestId, int error) {
        }

        default void endFile(int reason, int error, String errorText) {
            event(MpvEvent.MPV_EVENT_END_FILE);
        }
    }

    public interface LogObserver {
        void logMessage(String prefix, int level, String text);
    }

    public static final class MpvFormat {
        public static final int MPV_FORMAT_NONE = 0;
        public static final int MPV_FORMAT_STRING = 1;
        public static final int MPV_FORMAT_OSD_STRING = 2;
        public static final int MPV_FORMAT_FLAG = 3;
        public static final int MPV_FORMAT_INT64 = 4;
        public static final int MPV_FORMAT_DOUBLE = 5;
        public static final int MPV_FORMAT_NODE = 6;
        public static final int MPV_FORMAT_NODE_ARRAY = 7;
        public static final int MPV_FORMAT_NODE_MAP = 8;
        public static final int MPV_FORMAT_BYTE_ARRAY = 9;

        private MpvFormat() {
        }
    }

    public static final class MpvEvent {
        public static final int MPV_EVENT_NONE = 0;
        public static final int MPV_EVENT_SHUTDOWN = 1;
        public static final int MPV_EVENT_LOG_MESSAGE = 2;
        public static final int MPV_EVENT_GET_PROPERTY_REPLY = 3;
        public static final int MPV_EVENT_SET_PROPERTY_REPLY = 4;
        public static final int MPV_EVENT_COMMAND_REPLY = 5;
        public static final int MPV_EVENT_START_FILE = 6;
        public static final int MPV_EVENT_END_FILE = 7;
        public static final int MPV_EVENT_FILE_LOADED = 8;
        public static final int MPV_EVENT_IDLE = 11;
        public static final int MPV_EVENT_TICK = 14;
        public static final int MPV_EVENT_CLIENT_MESSAGE = 16;
        public static final int MPV_EVENT_VIDEO_RECONFIG = 17;
        public static final int MPV_EVENT_AUDIO_RECONFIG = 18;
        public static final int MPV_EVENT_SEEK = 20;
        public static final int MPV_EVENT_PLAYBACK_RESTART = 21;
        public static final int MPV_EVENT_PROPERTY_CHANGE = 22;
        public static final int MPV_EVENT_QUEUE_OVERFLOW = 24;
        public static final int MPV_EVENT_HOOK = 25;

        private MpvEvent() {
        }
    }

    public static final class MpvEndFileReason {
        public static final int MPV_END_FILE_REASON_UNKNOWN = -1;
        public static final int MPV_END_FILE_REASON_EOF = 0;
        public static final int MPV_END_FILE_REASON_STOP = 2;
        public static final int MPV_END_FILE_REASON_QUIT = 3;
        public static final int MPV_END_FILE_REASON_ERROR = 4;
        public static final int MPV_END_FILE_REASON_REDIRECT = 5;

        private MpvEndFileReason() {
        }
    }

    public static final class MpvError {
        public static final int MPV_ERROR_SUCCESS = 0;
        public static final int MPV_ERROR_EVENT_QUEUE_FULL = -1;
        public static final int MPV_ERROR_NOMEM = -2;
        public static final int MPV_ERROR_UNINITIALIZED = -3;
        public static final int MPV_ERROR_INVALID_PARAMETER = -4;
        public static final int MPV_ERROR_OPTION_NOT_FOUND = -5;
        public static final int MPV_ERROR_OPTION_FORMAT = -6;
        public static final int MPV_ERROR_OPTION_ERROR = -7;
        public static final int MPV_ERROR_PROPERTY_NOT_FOUND = -8;
        public static final int MPV_ERROR_PROPERTY_FORMAT = -9;
        public static final int MPV_ERROR_PROPERTY_UNAVAILABLE = -10;
        public static final int MPV_ERROR_PROPERTY_ERROR = -11;
        public static final int MPV_ERROR_COMMAND = -12;
        public static final int MPV_ERROR_LOADING_FAILED = -13;
        public static final int MPV_ERROR_AO_INIT_FAILED = -14;
        public static final int MPV_ERROR_VO_INIT_FAILED = -15;
        public static final int MPV_ERROR_NOTHING_TO_PLAY = -16;
        public static final int MPV_ERROR_UNKNOWN_FORMAT = -17;
        public static final int MPV_ERROR_UNSUPPORTED = -18;
        public static final int MPV_ERROR_NOT_IMPLEMENTED = -19;
        public static final int MPV_ERROR_GENERIC = -20;

        private MpvError() {
        }
    }
}
