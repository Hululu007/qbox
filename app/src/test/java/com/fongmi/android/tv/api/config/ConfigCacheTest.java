package com.fongmi.android.tv.api.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.setting.Setting;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 34)
public class ConfigCacheTest {

    @Before
    public void setUp() {
        Setting.putConfigCache(true);
        ConfigCache.clear();
    }

    @After
    public void tearDown() {
        ConfigCache.clear();
        Setting.putConfigCache(true);
    }

    @Test
    public void configCacheSettingDefaultsToEnabledAndToggles() {
        Setting.putConfigCache(true);
        assertTrue(Setting.isConfigCache());
        Setting.putConfigCache(false);
        assertFalse(Setting.isConfigCache());
    }

    @Test
    public void storageIsolatesByTypeAndUrlAndRespectsSetting() {
        Config vod = Config.create(BaseConfig.VOD).url("https://example.com/a.json");
        Config live = Config.create(BaseConfig.LIVE).url("https://example.com/a.json");
        Config other = Config.create(BaseConfig.VOD).url("https://example.com/b.json");

        ConfigCache.write(vod, "{\"sites\":[{\"key\":\"v1\"}]}");
        ConfigCache.write(live, "#EXTM3U\n");
        ConfigCache.write(other, "{\"sites\":[{\"key\":\"v2\"}]}");

        assertEquals("{\"sites\":[{\"key\":\"v1\"}]}", ConfigCache.read(vod));
        assertEquals("#EXTM3U\n", ConfigCache.read(live));
        assertEquals("{\"sites\":[{\"key\":\"v2\"}]}", ConfigCache.read(other));

        ConfigCache.remove(vod);
        assertNull(ConfigCache.read(vod));
        assertEquals("#EXTM3U\n", ConfigCache.read(live));

        Setting.putConfigCache(false);
        assertNull(ConfigCache.read(live));
        ConfigCache.write(vod, "should_not_persist");
        Setting.putConfigCache(true);
        assertNull(ConfigCache.read(vod));

        ConfigCache.clear();
        assertNull(ConfigCache.read(live));
        assertNull(ConfigCache.read(other));
    }

    @Test
    public void swrServesCacheImmediatelyThenUpdatesWhenRemoteChanges() throws Exception {
        Config cfg = Config.create(BaseConfig.VOD).url("https://example.com/swr-change.json");
        ConfigCache.write(cfg, "cached-v1");

        CountDownLatch remoteDone = new CountDownLatch(1);
        FakeConfig fake = new FakeConfig(cfg, () -> "remote-v2", remoteDone);

        CountDownLatch callbackSuccess = new CountDownLatch(1);
        AtomicInteger errorCount = new AtomicInteger();
        fake.loadCached(new Callback() {
            @Override
            public void success() {
                callbackSuccess.countDown();
            }

            @Override
            public void error(String msg) {
                errorCount.incrementAndGet();
            }
        });

        assertTrue("revalidation should finish", remoteDone.await(5, TimeUnit.SECONDS));
        ShadowLooper.shadowMainLooper().idle();

        assertEquals(0, callbackSuccess.getCount());
        assertEquals(0, errorCount.get());
        assertEquals(List.of("cached-v1", "remote-v2"), fake.parsedContents);
        assertEquals(2, fake.postCount.get());
        assertEquals("remote-v2", ConfigCache.read(cfg));
    }

    @Test
    public void swrSkipsReparseWhenRemoteMatchesCache() throws Exception {
        Config cfg = Config.create(BaseConfig.VOD).url("https://example.com/swr-same.json");
        ConfigCache.write(cfg, "same-payload");

        CountDownLatch remoteDone = new CountDownLatch(1);
        FakeConfig fake = new FakeConfig(cfg, () -> "same-payload", remoteDone);

        fake.loadCached(new Callback());
        assertTrue(remoteDone.await(5, TimeUnit.SECONDS));
        ShadowLooper.shadowMainLooper().idle();

        assertEquals(List.of("same-payload"), fake.parsedContents);
        assertEquals(1, fake.postCount.get());
    }

    @Test
    public void swrKeepsCacheSilentlyWhenRemoteFails() throws Exception {
        Config cfg = Config.create(BaseConfig.VOD).url("https://example.com/swr-offline.json");
        ConfigCache.write(cfg, "offline-snapshot");

        CountDownLatch remoteDone = new CountDownLatch(1);
        FakeConfig fake = new FakeConfig(cfg, () -> {
            throw new RuntimeException("offline");
        }, remoteDone);

        CountDownLatch callbackSuccess = new CountDownLatch(1);
        AtomicInteger errorCount = new AtomicInteger();
        fake.loadCached(new Callback() {
            @Override
            public void success() {
                callbackSuccess.countDown();
            }

            @Override
            public void error(String msg) {
                errorCount.incrementAndGet();
            }
        });

        assertTrue(remoteDone.await(5, TimeUnit.SECONDS));
        ShadowLooper.shadowMainLooper().idle();

        assertEquals(0, callbackSuccess.getCount());
        assertEquals(0, errorCount.get());
        assertEquals(List.of("offline-snapshot"), fake.parsedContents);
        assertEquals(1, fake.postCount.get());
        assertEquals("offline-snapshot", ConfigCache.read(cfg));
    }

    @Test
    public void explicitLoadFallsBackToCacheWhenOffline() throws Exception {
        Config cfg = Config.create(BaseConfig.VOD).url("https://example.com/fallback-offline.json");
        ConfigCache.write(cfg, "cached-fallback");

        CountDownLatch finished = new CountDownLatch(1);
        FakeConfig fake = new FakeConfig(cfg, () -> {
            throw new RuntimeException("timeout");
        }, finished);

        CountDownLatch callbackSuccess = new CountDownLatch(1);
        AtomicInteger errorCount = new AtomicInteger();
        fake.load(new Callback() {
            @Override
            public void success() {
                callbackSuccess.countDown();
            }

            @Override
            public void error(String msg) {
                errorCount.incrementAndGet();
            }
        });

        assertTrue(finished.await(5, TimeUnit.SECONDS));
        ShadowLooper.shadowMainLooper().idle();

        assertEquals(0, callbackSuccess.getCount());
        assertEquals(0, errorCount.get());
        assertEquals(List.of("cached-fallback"), fake.parsedContents);
        assertEquals(1, fake.postCount.get());
    }

    @FunctionalInterface
    private interface RemoteSupplier {
        String get() throws Exception;
    }

    private static final class FakeConfig extends BaseConfig {

        private final RemoteSupplier remote;
        private final CountDownLatch done;
        final List<String> parsedContents = new ArrayList<>();
        final AtomicInteger postCount = new AtomicInteger();

        FakeConfig(Config config, RemoteSupplier remote, CountDownLatch done) {
            this.config = config;
            this.remote = remote;
            this.done = done;
        }

        @Override
        protected String getTag() {
            return "FakeConfig";
        }

        @Override
        protected Config defaultConfig() {
            return config;
        }

        @Override
        protected void loadConfig(int id, Config config, Callback callback, boolean allowCacheFirst) {
            try {
                super.loadConfig(id, config, callback, allowCacheFirst);
            } finally {
                done.countDown();
            }
        }

        @Override
        protected String fetchRemote(Config config) throws Throwable {
            return remote.get();
        }

        @Override
        protected void parseContent(Config config, String content) {
            synchronized (parsedContents) {
                parsedContents.add(content);
            }
        }

        @Override
        protected void load(Config config) throws Throwable {
            String fresh = fetchRemote(config);
            parseContent(config, fresh);
            ConfigCache.write(config, fresh);
        }

        @Override
        protected boolean isLoaded() {
            return !parsedContents.isEmpty();
        }

        @Override
        protected void postEvent() {
            postCount.incrementAndGet();
        }
    }
}
