package com.github.catvod.utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 插件内的 catvod Path 最小替身。
 * <p>
 * 迅雷 SDK 源码（XLTaskHelper / GetTaskId）原本依赖 catvod 的 Path 工具，
 * 但插件不应拖入整个 catvod（okhttp / smbj / guava …），
 * 因此在这里用同包名同签名的最小实现替代，行为与 catvod 版本一致：
 * <ul>
 *     <li>{@link #list(File)}   —— 列子文件，目录不存在返回空数组</li>
 *     <li>{@link #clear(File)}  —— 删除文件（不抛异常）</li>
 *     <li>{@link #files(String)}—— 取插件私有目录下的文件</li>
 *     <li>{@link #copy(File, File)} —— 文件复制</li>
 * </ul>
 */
public final class Path {

    private Path() {
    }

    /** 插件进程的私有存储根（与宿主无关）。 */
    public static File root() {
        return com.ysbox.thunder.PluginEnv.get().getFilesDir();
    }

    public static File files(String name) {
        return new File(root(), name);
    }

    public static File[] list(File file) {
        File[] files = file == null ? null : file.listFiles();
        return files == null ? new File[0] : files;
    }

    public static void clear(File file) {
        try {
            if (file != null && file.exists()) file.delete();
        } catch (Throwable ignored) {
        }
    }

    public static void copy(File src, File dest) {
        try {
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public static List<File> listFiles(File file) {
        List<File> out = new ArrayList<>();
        for (File f : list(file)) out.add(f);
        return out;
    }
}
