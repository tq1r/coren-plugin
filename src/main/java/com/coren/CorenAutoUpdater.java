package com.coren;

import org.bukkit.command.CommandSender;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;

final class CorenAutoUpdater {
    private static final URI LATEST_RELEASE_API = URI.create("https://api.github.com/repos/tq1r/coren-plugin/releases/latest");
    private static final Pattern BUILD_TAG = Pattern.compile("\"tag_name\"\\s*:\\s*\"coren-build-(\\d+)\"");
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(12))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static final long MAX_JAR_BYTES = 128L * 1024L * 1024L;

    private final CorenPlugin plugin;
    private final int currentBuild;
    private final AtomicBoolean checkInProgress = new AtomicBoolean();

    CorenAutoUpdater(CorenPlugin plugin) {
        this.plugin = plugin;
        this.currentBuild = readCurrentBuild();
    }

    void checkAndStage(int lastStagedBuild, CommandSender sender) {
        if (!checkInProgress.compareAndSet(false, true)) {
            report(sender, "A Coren update check is already in progress.");
            return;
        }
        try {
            checkAndStageInternal(lastStagedBuild, sender);
        } finally {
            checkInProgress.set(false);
        }
    }

    private void checkAndStageInternal(int lastStagedBuild, CommandSender sender) {
        try {
            HttpRequest request = HttpRequest.newBuilder(LATEST_RELEASE_API)
                    .timeout(Duration.ofSeconds(20))
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Coren-Paper-Plugin-Updater")
                    .GET()
                    .build();
            HttpResponse<String> release = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
            if (release.statusCode() != 200) throw new IOException("GitHub release API returned HTTP " + release.statusCode());
            Matcher matcher = BUILD_TAG.matcher(release.body());
            if (!matcher.find()) throw new IOException("Latest GitHub release did not have a Coren build tag");
            int latestBuild = Integer.parseInt(matcher.group(1));
            if (latestBuild <= currentBuild) {
                report(sender, "Coren is up to date (build " + currentBuild + ").");
                return;
            }
            Path updateDirectory = plugin.getDataFolder().toPath().getParent().resolve("update");
            Path stagedJar = updateDirectory.resolve("Coren.jar");
            if (latestBuild <= lastStagedBuild && Files.isRegularFile(stagedJar)) {
                report(sender, "Coren build " + latestBuild + " is already staged for the next restart.");
                return;
            }

            URI downloadUri = URI.create("https://github.com/tq1r/coren-plugin/releases/download/coren-build-"
                    + latestBuild + "/Coren.jar");
            HttpRequest downloadRequest = HttpRequest.newBuilder(downloadUri)
                    .timeout(Duration.ofSeconds(120))
                    .header("User-Agent", "Coren-Paper-Plugin-Updater")
                    .GET()
                    .build();
            HttpResponse<byte[]> response = HTTP.send(downloadRequest, HttpResponse.BodyHandlers.ofByteArray());
            byte[] jar = response.body();
            if (response.statusCode() != 200) throw new IOException("Coren download returned HTTP " + response.statusCode());
            if (jar.length < 20_000 || jar.length > MAX_JAR_BYTES) throw new IOException("Downloaded JAR size was invalid: " + jar.length);

            Files.createDirectories(updateDirectory);
            Path temporaryJar = Files.createTempFile(updateDirectory, ".Coren-", ".tmp");
            try {
                Files.write(temporaryJar, jar);
                validateJar(temporaryJar, latestBuild);
                try {
                    Files.move(temporaryJar, stagedJar, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(temporaryJar, stagedJar, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporaryJar);
            }
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                plugin.recordStagedBuild(latestBuild);
                plugin.getLogger().info("Coren build " + latestBuild + " was staged in plugins/update/ for the next server restart.");
                if (sender != null) sender.sendMessage("Coren build " + latestBuild + " downloaded; restart the server to install it.");
            });
        } catch (Exception exception) {
            plugin.getLogger().warning("Automatic Coren update check failed: " + exception.getMessage());
            report(sender, "Coren update check failed: " + exception.getMessage());
        }
    }

    private int readCurrentBuild() {
        try (InputStream input = plugin.getResource("build.properties")) {
            if (input == null) return 0;
            Properties properties = new Properties();
            properties.load(input);
            return Integer.parseInt(properties.getProperty("build", "0").trim());
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void validateJar(Path jarPath, int expectedBuild) throws IOException {
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            ZipEntry pluginYml = jar.getEntry("plugin.yml");
            ZipEntry buildProperties = jar.getEntry("build.properties");
            if (pluginYml == null || buildProperties == null) throw new IOException("Downloaded file is not a Coren plugin JAR");
            try (InputStream ymlInput = jar.getInputStream(pluginYml);
                 InputStream buildInput = jar.getInputStream(buildProperties)) {
                String yml = new String(ymlInput.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                Properties build = new Properties();
                build.load(buildInput);
                if (!yml.contains("main: com.coren.CorenPlugin")) throw new IOException("Downloaded JAR has an unexpected plugin main class");
                if (Integer.parseInt(build.getProperty("build", "0").trim()) != expectedBuild) {
                    throw new IOException("Downloaded JAR build number did not match its release tag");
                }
            }
        }
    }

    private void report(CommandSender sender, String message) {
        if (sender == null) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> sender.sendMessage(message));
    }
}
