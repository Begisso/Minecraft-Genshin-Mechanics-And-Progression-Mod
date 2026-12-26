package com.genshincraft.client;

import com.genshincraft.GenshinCraftMod;
import com.genshincraft.util.GitUpdateRules;
import com.genshincraft.util.GitUpdateRules.BuildMetadata;
import com.genshincraft.util.GitUpdateRules.UpdateInfo;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Asynchronous client-side GitHub update checker for GenshinCraft.
 * Checks immediately when joining a world and re-checks periodically (every 5 minutes, using HTTP ETag / 304)
 * so players receive a clickable Minecraft chat notification whenever a new version or commit lands on Git!
 */
public final class GitUpdateChecker {
    private GitUpdateChecker() {}

    private static final long POLL_INTERVAL_MS = 5L * 60L * 1000L; // 5 minutes live polling while playing
    private static final int JOIN_ANNOUNCE_DELAY_TICKS = 60;       // 3s after join so chat isn't buried

    private static final BuildMetadata LOCAL = GitUpdateRules.loadBuildMetadata();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final AtomicBoolean CHECK_IN_FLIGHT = new AtomicBoolean(false);

    private static volatile long lastCheckMs = 0L;
    private static volatile String releaseEtag = null;
    private static volatile String compareEtag = null;
    private static volatile UpdateInfo latestFound = null;
    private static volatile String lastAnnouncedKeyThisWorld = null;
    private static volatile int joinDelayTicks = 0;
    private static volatile boolean inWorld = false;

    public static void onWorldJoin() {
        inWorld = true;
        lastAnnouncedKeyThisWorld = null;
        joinDelayTicks = JOIN_ANNOUNCE_DELAY_TICKS;
        triggerAsyncCheck();
    }

    public static void onDisconnect() {
        inWorld = false;
        joinDelayTicks = 0;
        lastAnnouncedKeyThisWorld = null;
    }

    public static void tickClient(Minecraft client) {
        if (!inWorld || client == null || client.player == null || client.getConnection() == null) return;

        if (joinDelayTicks > 0) {
            joinDelayTicks--;
            return;
        }

        // Periodic live background check while playing so newly pushed Git updates notify in real time!
        long now = System.currentTimeMillis();
        if (now - lastCheckMs >= POLL_INTERVAL_MS) {
            triggerAsyncCheck();
        }

        // Announce any newly discovered update once per unique release/commit key in this world session!
        UpdateInfo found = latestFound;
        if (found != null && !found.uniqueKey().equals(lastAnnouncedKeyThisWorld)) {
            lastAnnouncedKeyThisWorld = found.uniqueKey();
            sendChatNotification(client, found);
        }
    }

    private static void triggerAsyncCheck() {
        if (!CHECK_IN_FLIGHT.compareAndSet(false, true)) return;
        lastCheckMs = System.currentTimeMillis();
        CompletableFuture.runAsync(() -> {
            try {
                UpdateInfo result = fetchLatestUpdate();
                if (result != null) {
                    latestFound = result;
                }
            } catch (Exception e) {
                GenshinCraftMod.LOGGER.debug("GenshinCraft Git update check skipped: {}", e.getMessage());
            } finally {
                CHECK_IN_FLIGHT.set(false);
            }
        });
    }

    private static UpdateInfo fetchLatestUpdate() {
        // 1. Check latest GitHub Release (if any release tag is newer than mod.version)
        FetchResult rel = httpGet(GitUpdateRules.latestReleaseApiUrl(LOCAL.gitRepo()), releaseEtag, true);
        if (rel != null) {
            if (rel.etag != null) releaseEtag = rel.etag;
            if (rel.status == 200) {
                UpdateInfo relInfo = GitUpdateRules.parseReleaseUpdate(rel.body, LOCAL);
                if (relInfo != null) return relInfo;
            }
        }

        // 2. Check GitHub branch compare against the exact commit baked into this JAR!
        if (LOCAL.hasValidCommit()) {
            FetchResult cmp = httpGet(
                    GitUpdateRules.compareApiUrl(LOCAL.gitRepo(), LOCAL.gitCommit(), LOCAL.gitBranch()),
                    compareEtag, true);
            if (cmp != null) {
                if (cmp.etag != null) compareEtag = cmp.etag;
                if (cmp.status == 304) {
                    // Nothing changed since our last check (costs 0 GitHub API rate limit)!
                    return latestFound;
                }
                if (cmp.status == 200) {
                    UpdateInfo cmpInfo = GitUpdateRules.parseCompareUpdate(cmp.body, LOCAL);
                    if (cmpInfo != null) return cmpInfo;
                    // Strictly identical or ahead locally -> clear any stale finding
                    latestFound = null;
                    return null;
                }
            }
        }

        // 3. Zero-rate-limit fallback: raw gradle.properties mod_version check on main branch!
        FetchResult raw = httpGet(GitUpdateRules.rawGradlePropsUrl(LOCAL.gitRepo(), LOCAL.gitBranch()), null, false);
        if (raw != null && raw.status == 200) {
            return GitUpdateRules.parseGradlePropertiesUpdate(raw.body, LOCAL);
        }
        return latestFound;
    }

    private record FetchResult(int status, String body, String etag) {}

    private static FetchResult httpGet(String url, String etag, boolean githubApi) {
        try {
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", "GenshinCraft-Mod/" + LOCAL.modVersion())
                    .GET();
            if (githubApi) {
                req.header("Accept", "application/vnd.github+json");
            }
            if (etag != null && !etag.isBlank()) {
                req.header("If-None-Match", etag);
            }
            HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
            String nextEtag = resp.headers().firstValue("ETag").orElse(etag);
            return new FetchResult(resp.statusCode(), resp.body(), nextEtag);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void sendChatNotification(Minecraft client, UpdateInfo info) {
        if (client.player == null) return;

        String repoUrl = GitUpdateRules.repoHtmlUrl(LOCAL.gitRepo());
        String targetUrl = (info.linkUrl() != null && !info.linkUrl().isBlank()) ? info.linkUrl() : repoUrl;

        // Line 1: Header + version/commit badge
        MutableComponent line1 = Component.literal("✦ [GenshinCraft] ")
                .withStyle(Style.EMPTY.withColor(0xFFD866).withBold(true))
                .append(Component.literal("New update available on GitHub! ")
                        .withStyle(Style.EMPTY.withColor(0xFFFFFF).withBold(false)))
                .append(Component.literal("(" + info.badgeLabel() + ")")
                        .withStyle(Style.EMPTY.withColor(0x70F4FF).withBold(false)));

        // Line 2: Latest commit/release summary
        MutableComponent line2 = Component.literal("  Latest: ")
                .withStyle(Style.EMPTY.withColor(0xB8C4D4))
                .append(Component.literal(info.summaryLine())
                        .withStyle(Style.EMPTY.withColor(0xE8F4FF)));

        // Line 3: Clickable button + clickable GitHub link!
        URI targetUri = safeUri(targetUrl, repoUrl);
        URI repoUri = safeUri(repoUrl, repoUrl);

        MutableComponent line3 = Component.literal("  ➜ ")
                .withStyle(Style.EMPTY.withColor(0xFFD866))
                .append(Component.literal("[Open Update on GitHub]")
                        .withStyle(Style.EMPTY
                                .withColor(ChatFormatting.AQUA)
                                .withBold(true)
                                .withUnderlined(true)
                                .withClickEvent(new ClickEvent.OpenUrl(targetUri))
                                .withHoverEvent(new HoverEvent.ShowText(
                                        Component.literal("Click to open " + targetUri)))))
                .append(Component.literal("  ")
                        .withStyle(Style.EMPTY))
                .append(Component.literal(repoUrl)
                        .withStyle(Style.EMPTY
                                .withColor(0x88CCFF)
                                .withUnderlined(true)
                                .withClickEvent(new ClickEvent.OpenUrl(repoUri))
                                .withHoverEvent(new HoverEvent.ShowText(
                                        Component.literal("Click to open GenshinCraft GitHub repository")))));

        client.player.sendSystemMessage(line1);
        client.player.sendSystemMessage(line2);
        client.player.sendSystemMessage(line3);
        client.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.45f, 1.35f);
    }

    private static URI safeUri(String url, String fallback) {
        try {
            return URI.create(url);
        } catch (Exception ignored) {
            return URI.create(fallback);
        }
    }
}
