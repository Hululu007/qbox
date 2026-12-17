package com.fongmi.android.tv.api.config;

import android.text.TextUtils;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.event.ConfigEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.server.Server;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.Task;
import com.fongmi.android.tv.utils.UrlUtil;
import com.github.catvod.bean.Header;
import com.github.catvod.bean.Proxy;
import com.github.catvod.net.OkHttp;
import com.github.catvod.utils.Json;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.InterruptedIOException;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

abstract class BaseConfig {

    public static final int VOD = 0;
    public static final int LIVE = 1;

    private final AtomicInteger taskId = new AtomicInteger(0);

    protected boolean sync;
    protected volatile Config config;
    private volatile Future<?> future;

    protected abstract String getTag();

    protected abstract Config defaultConfig();

    protected abstract void load(Config config) throws Throwable;

    protected abstract boolean isLoaded();

    protected String fetchRemote(Config config) throws Throwable {
        return null;
    }

    protected void parseContent(Config config, String content) throws Throwable {
    }

    public synchronized void ensureLoaded() {
        try {
            if (isLoaded()) return;
            if (config == null) config = defaultConfig();
            Server.get().start();
            load(config);
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    protected void postEvent() {
        ConfigEvent.common();
    }

    public boolean needSync(String url) {
        return sync || config == null || TextUtils.isEmpty(config.getUrl()) || url.equals(config.getUrl());
    }

    public Config getConfig() {
        return config == null ? defaultConfig() : config;
    }

    protected void setHeaders(List<Header> headers) {
        OkHttp.responseInterceptor().addAll(headers);
    }

    protected void setProxy(List<Proxy> proxy) {
        OkHttp.selector().addAll(proxy);
    }

    protected void setHosts(List<String> hosts) {
        OkHttp.dns().addAll(hosts);
    }

    public void load(Callback callback) {
        loadAsync(callback, false);
    }

    public void loadCached(Callback callback) {
        loadAsync(callback, true);
    }

    private void loadAsync(Callback callback, boolean allowCacheFirst) {
        int id = taskId.incrementAndGet();
        if (future != null && !future.isDone()) future.cancel(true);
        future = Task.submit(() -> loadConfig(id, config, callback, allowCacheFirst));
        callback.start();
    }

    protected void loadConfig(int id, Config config, Callback callback) {
        loadConfig(id, config, callback, false);
    }

    protected void loadConfig(int id, Config config, Callback callback, boolean allowCacheFirst) {
        boolean cachedHit = false;
        try {
            Server.get().start();
            OkHttp.cancel(getTag());
            if (allowCacheFirst && Setting.isConfigCache()) {
                String cached = ConfigCache.read(config);
                if (!TextUtils.isEmpty(cached)) {
                    try {
                        parseContent(config, cached);
                        if (taskId.get() != id) return;
                        cachedHit = true;
                        postEvent();
                        App.post(callback::success);
                        revalidate(id, config, cached);
                        return;
                    } catch (Throwable ignored) {
                        ConfigCache.remove(config);
                    }
                }
            }
            load(config);
            if (taskId.get() != id) return;
            if (config.equals(this.config)) config.update();
            App.post(() -> Notify.show(config.getNotice()));
            App.post(callback::success);
        } catch (Throwable e) {
            e.printStackTrace();
            if (isCanceled(e)) return;
            if (taskId.get() != id) return;
            if (!allowCacheFirst && Setting.isConfigCache() && fallbackCached(config)) {
                App.post(() -> Notify.show(R.string.config_cache_fallback));
                App.post(callback::success);
                return;
            }
            if (TextUtils.isEmpty(config.getUrl())) App.post(() -> callback.error(""));
            else App.post(() -> callback.error(Notify.getError(R.string.error_config_get, e)));
        } finally {
            if (taskId.get() == id && !cachedHit) postEvent();
        }
    }

    private void revalidate(int id, Config config, String cached) {
        try {
            String fresh = fetchRemote(config);
            if (taskId.get() != id || TextUtils.isEmpty(fresh)) return;
            if (fresh.equals(cached)) {
                if (config.equals(this.config)) config.update();
                return;
            }
            parseContent(config, fresh);
            if (taskId.get() != id) return;
            if (config == this.config) ConfigCache.write(config, fresh);
            if (config.equals(this.config)) config.update();
            App.post(() -> Notify.show(config.getNotice()));
            postEvent();
        } catch (Throwable e) {
            if (!isCanceled(e)) {
                e.printStackTrace();
                if (taskId.get() == id) App.post(() -> Notify.show(R.string.config_cache_fallback));
            }
        }
    }

    private boolean fallbackCached(Config config) {
        String cached = ConfigCache.read(config);
        if (TextUtils.isEmpty(cached)) return false;
        try {
            parseContent(config, cached);
            return true;
        } catch (Throwable ignored) {
            ConfigCache.remove(config);
            return false;
        }
    }

    protected boolean isCanceled(Throwable e) {
        if ("Canceled".equals(e.getMessage())) return true;
        if (e instanceof InterruptedException) return true;
        if (e instanceof InterruptedIOException) return true;
        return e.getCause() instanceof InterruptedIOException;
    }

    protected JsonArray fetchArray(JsonObject object, String key) {
        if (!object.has(key)) return new JsonArray();
        JsonElement element = object.get(key);
        if (element.isJsonObject()) return new JsonArray();
        if (element.isJsonPrimitive()) element = fetch(element.getAsString());
        JsonArray result = new JsonArray();
        for (JsonElement item : element.getAsJsonArray()) {
            if (item.isJsonPrimitive()) result.addAll(fetch(item.getAsString()));
            else if (item.isJsonObject()) result.add(item);
        }
        return result;
    }

    private JsonArray fetch(String url) {
        try {
            JsonElement parsed = Json.parse(OkHttp.string(UrlUtil.convert(url)));
            return parsed.isJsonArray() ? parsed.getAsJsonArray() : new JsonArray();
        } catch (Exception e) {
            return new JsonArray();
        }
    }
}
