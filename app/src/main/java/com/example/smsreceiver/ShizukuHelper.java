package com.example.smsreceiver;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

final class ShizukuHelper {

    private static final String TAG = "ShizukuHelper";
    private static final long COMMAND_TIMEOUT_MS = 2000L;
    private static final long BINDER_WAIT_COOLDOWN_MS = 5000L;
    private static final int MAX_LOG_OUTPUT = 2048;

    private static volatile long lastBinderWaitElapsedMs = -BINDER_WAIT_COOLDOWN_MS;

    private ShizukuHelper() {
    }

    static boolean isBinderAvailable() {
        try {
            return !Shizuku.isPreV11() && Shizuku.pingBinder();
        } catch (Throwable t) {
            Log.i(TAG, "Binder availability check failed: " + t);
            return false;
        }
    }

    static boolean isAvailable() {
        try {
            if (Shizuku.isPreV11()) {
                Log.i(TAG, "Shizuku unavailable: pre-v11 server");
                return false;
            }
            if (!Shizuku.pingBinder()) {
                Log.i(TAG, "Shizuku unavailable: binder not bound yet");
                return false;
            }
            boolean granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
            Log.i(TAG, granted ? "Shizuku branch available: bound and granted"
                    : "Shizuku branch skipped: bound but permission not granted");
            return granted;
        } catch (Throwable t) {
            Log.i(TAG, "Shizuku availability check failed: " + t);
            return false;
        }
    }

    static void requestPermission(int requestCode) {
        if (!isBinderAvailable()) return;
        try {
            Shizuku.requestPermission(requestCode);
        } catch (Throwable t) {
            Log.i(TAG, "Shizuku permission request failed: " + t);
        }
    }

    static boolean ensureAvailable(Context context, long timeoutMs) {
        if (isBinderAvailable()) return true;

        long now = SystemClock.elapsedRealtime();
        synchronized (ShizukuHelper.class) {
            if (isBinderAvailable()) return true;
            if (now - lastBinderWaitElapsedMs < BINDER_WAIT_COOLDOWN_MS) return false;
            lastBinderWaitElapsedMs = now;
        }

        if (!isShizukuClientPresent(context)) {
            Log.i(TAG, "Binder not bound and Shizuku/Sui not detected; skipping wait");
            return false;
        }

        Log.i(TAG, "Binder not bound yet; waiting up to " + timeoutMs + "ms for Shizuku");
        final CountDownLatch latch = new CountDownLatch(1);
        HandlerThread thread = new HandlerThread("shizuku-binder-wait");
        thread.start();
        Handler handler = new Handler(thread.getLooper());
        Shizuku.OnBinderReceivedListener listener = () -> {
            Log.i(TAG, "Binder received during wait");
            latch.countDown();
        };

        try {
            Shizuku.addBinderReceivedListenerSticky(listener, handler);
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable t) {
            Log.i(TAG, "Binder wait error: " + t);
        } finally {
            try {
                Shizuku.removeBinderReceivedListener(listener);
            } catch (Throwable ignored) {
            }
            thread.quitSafely();
        }

        boolean available = isBinderAvailable();
        Log.i(TAG, "Binder wait finished: bound=" + available);
        return available;
    }

    private static boolean isShizukuClientPresent(Context context) {
        try {
            context.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            return true;
        } catch (Throwable ignored) {
        }
        try {
            return rikka.sui.Sui.isSui();
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean runShellCommand(String command) {
        if (command == null || command.trim().isEmpty()) return false;
        if (!isAvailable()) {
            Log.i(TAG, "Shell branch skipped (not bound/granted): " + command);
            return false;
        }

        IRemoteProcess process = null;
        try {
            IBinder binder = Shizuku.getBinder();
            if (binder == null || !binder.pingBinder()) {
                Log.i(TAG, "Shell branch skipped (binder dead): " + command);
                return false;
            }
            IShizukuService service = IShizukuService.Stub.asInterface(binder);
            process = service.newProcess(new String[]{"sh", "-c", command}, null, null);
            closeQuietly(process.getOutputStream());
            boolean finished = process.waitForTimeout(COMMAND_TIMEOUT_MS, "MILLISECONDS");
            if (!finished) {
                destroyQuietly(process);
                Log.i(TAG, "Shell branch timed out after " + COMMAND_TIMEOUT_MS + "ms: " + command);
                return false;
            }
            int exitCode = process.exitValue();
            String stdout = readProcessOutput(process, false);
            String stderr = readProcessOutput(process, true);
            Log.i(TAG, "Shell branch ran: exit=" + exitCode + " cmd=" + command
                    + (stdout.isEmpty() ? "" : " stdout=" + stdout)
                    + (stderr.isEmpty() ? "" : " stderr=" + stderr));
            return exitCode == 0;
        } catch (Throwable t) {
            destroyQuietly(process);
            Log.i(TAG, "Shell branch error: cmd=" + command + " error=" + t);
            return false;
        }
    }

    private static String readProcessOutput(IRemoteProcess process, boolean error) {
        if (process == null) return "";
        ParcelFileDescriptor pfd = null;
        try {
            pfd = error ? process.getErrorStream() : process.getInputStream();
            if (pfd == null) return "";
            try (InputStream is = new ParcelFileDescriptor.AutoCloseInputStream(pfd)) {
                pfd = null;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[1024];
                int n;
                while ((n = is.read(buf)) != -1 && bos.size() < MAX_LOG_OUTPUT) {
                    bos.write(buf, 0, n);
                }
                return new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
            }
        } catch (Throwable t) {
            return "";
        } finally {
            closeQuietly(pfd);
        }
    }

    private static void destroyQuietly(IRemoteProcess process) {
        if (process == null) return;
        try {
            process.destroy();
        } catch (Throwable ignored) {
        }
    }

    private static void closeQuietly(ParcelFileDescriptor pfd) {
        if (pfd == null) return;
        try {
            pfd.close();
        } catch (Throwable ignored) {
        }
    }
}
