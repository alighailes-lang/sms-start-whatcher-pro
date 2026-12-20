package com.example.smsreceiver;

import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

final class ShizukuHelper {

    private static final long COMMAND_TIMEOUT_MS = 2000L;

    private ShizukuHelper() {
    }

    static boolean isBinderAvailable() {
        try {
            return !Shizuku.isPreV11() && Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean isAvailable() {
        try {
            if (!isBinderAvailable()) return false;
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    static void requestPermission(int requestCode) {
        if (!isBinderAvailable()) return;
        try {
            Shizuku.requestPermission(requestCode);
        } catch (Throwable ignored) {
        }
    }

    static boolean runShellCommand(String command) {
        if (command == null || command.trim().isEmpty()) return false;
        if (!isAvailable()) return false;

        IRemoteProcess process = null;
        try {
            IBinder binder = Shizuku.getBinder();
            if (binder == null || !binder.pingBinder()) return false;
            IShizukuService service = IShizukuService.Stub.asInterface(binder);
            process = service.newProcess(new String[]{"sh", "-c", command}, null, null);
            closeQuietly(process.getOutputStream());
            boolean finished = process.waitForTimeout(COMMAND_TIMEOUT_MS, "MILLISECONDS");
            if (!finished) {
                destroyQuietly(process);
                return false;
            }
            return process.exitValue() == 0;
        } catch (Throwable t) {
            destroyQuietly(process);
            return false;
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
