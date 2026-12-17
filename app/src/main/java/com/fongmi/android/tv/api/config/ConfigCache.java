package com.fongmi.android.tv.api.config;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.setting.Setting;
import com.github.catvod.utils.Util;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * 播放源（点播/直播）本地快照缓存：
 * <ul>
 *   <li>以 {@code type + "|" + url} 的 MD5 为文件名存在 {@code cacheDir/config_cache/} 下，规避 SQLite 2MB 限制并接入“清除缓存”。</li>
 *   <li>使用临时文件写入后原子替换，避免写入中途崩溃留下损坏配置。</li>
 * </ul>
 */
public final class ConfigCache {

    private static final String DIR_NAME = "config_cache";

    private ConfigCache() {
    }

    static File getDir() {
        return new File(App.get().getCacheDir(), DIR_NAME);
    }

    static File fileFor(Config config) {
        if (config == null || config.isEmpty()) return null;
        String key = Util.md5(config.getType() + "|" + config.getUrl());
        if (TextUtils.isEmpty(key)) return null;
        return new File(getDir(), key + ".cache");
    }

    public static String read(Config config) {
        if (!Setting.isConfigCache()) return null;
        File file = fileFor(config);
        if (file == null || !file.isFile() || file.length() <= 0) return null;
        try {
            String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            return TextUtils.isEmpty(content) ? null : content;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static synchronized void write(Config config, String content) {
        if (!Setting.isConfigCache() || TextUtils.isEmpty(content)) return;
        File target = fileFor(config);
        if (target == null) return;
        File temp = new File(target.getParentFile(), target.getName() + ".tmp");
        try {
            File dir = target.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            Files.writeString(temp.toPath(), content, StandardCharsets.UTF_8);
            try {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (Throwable ignored) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Throwable ignored) {
            temp.delete();
        }
    }

    public static synchronized void remove(Config config) {
        File target = fileFor(config);
        if (target != null && target.exists()) target.delete();
    }

    public static synchronized void clear() {
        File dir = getDir();
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) file.delete();
    }
}
