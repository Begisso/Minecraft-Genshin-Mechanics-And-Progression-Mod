package com.genshincraft.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Pure, testable GitHub update parsing and version comparison rules for GenshinCraft.
 * Supports GitHub Releases (/releases/latest), branch commit comparison (/compare/<local>...main),
 * and raw gradle.properties fallback so players get notified whenever a new version or commit lands on Git.
 */
public final class GitUpdateRules {
    private GitUpdateRules() {}

    public static final String DEFAULT_REPO = "Begisso/Minecraft-Genshin-Mechanics-And-Progression-Mod";
    public static final String DEFAULT_BRANCH = "main";
    public static final String DEFAULT_VERSION = "0.2.0-26.4.1";

    public record BuildMetadata(String modVersion, String gitCommit, String gitBranch, String gitRepo) {
        public String shortCommit() {
            if (gitCommit == null || gitCommit.isBlank() || "unknown".equalsIgnoreCase(gitCommit)) return "unknown";
            return gitCommit.length() > 7 ? gitCommit.substring(0, 7) : gitCommit;
        }

        public boolean hasValidCommit() {
            return gitCommit != null && gitCommit.matches("[0-9a-fA-F]{7,40}");
        }
    }

    public record UpdateInfo(
            String uniqueKey,
            String badgeLabel,
            String summaryLine,
            String linkUrl
    ) {}

    public static BuildMetadata loadBuildMetadata() {
        try (InputStream is = GitUpdateRules.class.getResourceAsStream("/genshincraft-build.properties")) {
            if (is != null) {
                Properties props = new Properties();
                props.load(new InputStreamReader(is, StandardCharsets.UTF_8));
                String ver = clean(props.getProperty("mod.version"), DEFAULT_VERSION);
                String sha = clean(props.getProperty("git.commit"), "unknown");
                String branch = clean(props.getProperty("git.branch"), DEFAULT_BRANCH);
                String repo = clean(props.getProperty("git.repo"), DEFAULT_REPO);
                return new BuildMetadata(ver, sha, branch, repo);
            }
        } catch (Exception ignored) {
        }
        return new BuildMetadata(DEFAULT_VERSION, "unknown", DEFAULT_BRANCH, DEFAULT_REPO);
    }

    private static String clean(String value, String fallback) {
        if (value == null) return fallback;
        String t = value.trim();
        if (t.isEmpty() || t.startsWith("${")) return fallback;
        return t;
    }

    public static String repoHtmlUrl(String repo) {
        String r = clean(repo, DEFAULT_REPO);
        return "https://github.com/" + r;
    }

    public static String latestReleaseApiUrl(String repo) {
        return "https://api.github.com/repos/" + clean(repo, DEFAULT_REPO) + "/releases/latest";
    }

    public static String compareApiUrl(String repo, String localSha, String branch) {
        return "https://api.github.com/repos/" + clean(repo, DEFAULT_REPO)
                + "/compare/" + localSha + "..." + clean(branch, DEFAULT_BRANCH);
    }

    public static String rawGradlePropsUrl(String repo, String branch) {
        return "https://raw.githubusercontent.com/" + clean(repo, DEFAULT_REPO)
                + "/" + clean(branch, DEFAULT_BRANCH) + "/gradle.properties";
    }

    /**
     * Compares two mod version strings (e.g. "v0.2.1-26.4.1" vs "0.2.0-26.4.1").
     * Returns positive if {@code remoteVersion} is newer than {@code localVersion}.
     */
    public static int compareVersions(String remoteVersion, String localVersion) {
        if (remoteVersion == null || localVersion == null) return 0;
        String rClean = stripPrefix(remoteVersion.trim());
        String lClean = stripPrefix(localVersion.trim());
        if (rClean.equalsIgnoreCase(lClean)) return 0;

        String[] rDash = rClean.split("-", 2);
        String[] lDash = lClean.split("-", 2);
        int coreCmp = compareDotNumbers(rDash[0], lDash[0]);
        if (coreCmp != 0) return coreCmp;

        if (rDash.length > 1 && lDash.length > 1) {
            return compareDotNumbers(rDash[1], lDash[1]);
        }
        return 0;
    }

    private static String stripPrefix(String v) {
        if (v.startsWith("v") || v.startsWith("V")) return v.substring(1);
        return v;
    }

    private static int compareDotNumbers(String a, String b) {
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int max = Math.max(pa.length, pb.length);
        for (int i = 0; i < max; i++) {
            int na = i < pa.length ? parseLeadingInt(pa[i]) : 0;
            int nb = i < pb.length ? parseLeadingInt(pb[i]) : 0;
            if (na != nb) return Integer.compare(na, nb);
        }
        return 0;
    }

    private static int parseLeadingInt(String token) {
        if (token == null || token.isEmpty()) return 0;
        int val = 0;
        boolean any = false;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (c >= '0' && c <= '9') {
                val = val * 10 + (c - '0');
                any = true;
            } else {
                break;
            }
        }
        return any ? val : 0;
    }

    /** Parses GitHub /releases/latest JSON and returns an UpdateInfo if the release tag is newer than local. */
    public static UpdateInfo parseReleaseUpdate(String json, BuildMetadata local) {
        if (json == null || json.isBlank() || local == null) return null;
        try {
            JsonElement rootEl = JsonParser.parseString(json);
            if (!rootEl.isJsonObject()) return null;
            JsonObject obj = rootEl.getAsJsonObject();
            if (obj.has("draft") && obj.get("draft").getAsBoolean()) return null;
            String tag = getString(obj, "tag_name");
            if (tag.isEmpty()) return null;
            if (compareVersions(tag, local.modVersion()) <= 0) return null;

            String title = getString(obj, "name");
            if (title.isEmpty()) title = tag;
            String url = getString(obj, "html_url");
            if (url.isEmpty()) url = repoHtmlUrl(local.gitRepo()) + "/releases";
            return new UpdateInfo(
                    "release:" + tag,
                    tag,
                    truncate(title, 84),
                    url
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Parses GitHub /compare/<localSha>...<branch> JSON.
     * Triggers ONLY when GitHub's branch is strictly ahead of the installed build ({@code ahead_by > 0}),
     * so unpushed local dev builds never cause false update alerts.
     */
    public static UpdateInfo parseCompareUpdate(String json, BuildMetadata local) {
        if (json == null || json.isBlank() || local == null) return null;
        try {
            JsonElement rootEl = JsonParser.parseString(json);
            if (!rootEl.isJsonObject()) return null;
            JsonObject obj = rootEl.getAsJsonObject();
            int aheadBy = obj.has("ahead_by") && obj.get("ahead_by").isJsonPrimitive()
                    ? obj.get("ahead_by").getAsInt() : 0;
            String status = getString(obj, "status");
            if (aheadBy <= 0 || (!"ahead".equals(status) && !"diverged".equals(status))) {
                return null;
            }

            String latestSha = "";
            String latestMsg = "";
            String latestUrl = getString(obj, "html_url");
            if (obj.has("commits") && obj.get("commits").isJsonArray()) {
                JsonArray commits = obj.getAsJsonArray("commits");
                if (!commits.isEmpty()) {
                    JsonObject last = commits.get(commits.size() - 1).getAsJsonObject();
                    latestSha = getString(last, "sha");
                    String commitHtml = getString(last, "html_url");
                    if (!commitHtml.isEmpty()) latestUrl = commitHtml;
                    if (last.has("commit") && last.get("commit").isJsonObject()) {
                        latestMsg = firstLine(getString(last.getAsJsonObject("commit"), "message"));
                    }
                }
            }
            String shortSha = latestSha.length() > 7 ? latestSha.substring(0, 7) : latestSha;
            if (latestUrl.isEmpty()) latestUrl = repoHtmlUrl(local.gitRepo());
            String countLabel = aheadBy == 1 ? "1 new commit" : (aheadBy + " new commits");
            String badge = shortSha.isEmpty() ? countLabel : (countLabel + " · " + shortSha);
            String summary = latestMsg.isEmpty() ? ("New update on " + local.gitBranch() + " branch") : truncate(latestMsg, 84);
            String key = "commit:" + (latestSha.isEmpty() ? String.valueOf(aheadBy) : latestSha);
            return new UpdateInfo(key, badge, summary, latestUrl);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Fallback: parses raw gradle.properties from GitHub when GitHub API is unavailable or local commit is unknown. */
    public static UpdateInfo parseGradlePropertiesUpdate(String rawProperties, BuildMetadata local) {
        if (rawProperties == null || rawProperties.isBlank() || local == null) return null;
        for (String rawLine : rawProperties.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.startsWith("mod_version=")) {
                String remoteVer = line.substring("mod_version=".length()).trim();
                if (!remoteVer.isEmpty() && compareVersions(remoteVer, local.modVersion()) > 0) {
                    return new UpdateInfo(
                            "version:" + remoteVer,
                            "v" + remoteVer,
                            "GenshinCraft " + remoteVer + " is available on GitHub",
                            repoHtmlUrl(local.gitRepo())
                    );
                }
            }
        }
        return null;
    }

    private static String getString(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) return "";
        try {
            return obj.get(key).getAsString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    private static String firstLine(String text) {
        if (text == null || text.isBlank()) return "";
        int nl = text.indexOf('\n');
        String s = nl >= 0 ? text.substring(0, nl) : text;
        return s.replace('\r', ' ').trim();
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() <= maxLen ? s : s.substring(0, Math.max(1, maxLen - 1)) + "…";
    }
}
