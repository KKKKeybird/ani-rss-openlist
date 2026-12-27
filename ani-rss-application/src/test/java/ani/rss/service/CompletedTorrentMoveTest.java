package ani.rss.service;

import ani.rss.commons.GsonStatic;
import ani.rss.commons.MavenUtils;
import ani.rss.download.qBittorrent;
import ani.rss.util.other.ConfigUtil;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class CompletedTorrentMoveTest {
    @Test
    @Timeout(20)
    void waitsForActualContentAfterSavePathChanges(@TempDir Path directory) throws Exception {
        Path source = Files.createDirectory(directory.resolve("source"));
        Path target = Files.createDirectory(directory.resolve("target"));
        Path video = Files.writeString(source.resolve("E01.mkv"), "episode");
        Path destination = target.resolve("E01.mkv");
        var snapshots = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v2/torrents/info", exchange -> {
            int snapshot = snapshots.incrementAndGet();
            if (snapshot == 3) {
                Files.move(video, destination);
            }
            boolean moving = snapshot < 3;
            var task = Map.of("hash", "example", "name", "Example", "tags", "ani-rss",
                    "save_path", target.toString(), "content_path", (moving ? video : destination).toString(),
                    "state", moving ? "moving" : "stoppedUP");
            byte[] data = GsonStatic.toJson(List.of(task)).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        server.createContext("/api/v2/torrents/files", exchange -> {
            byte[] data = "[{\"name\":\"E01.mkv\",\"size\":7}]".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        String previousHost = ConfigUtil.CONFIG.getDownloadToolHost();
        Object previousVersion = ReflectionTestUtils.getField(MavenUtils.class, "version");
        server.start();
        try {
            ReflectionTestUtils.setField(MavenUtils.class, "version", "test");
            ConfigUtil.CONFIG.setDownloadToolHost("http://127.0.0.1:" + server.getAddress().getPort());
            new qBittorrent(mock(DownloadService.class)).moveCompletedTorrents(source.toString(), target.toString());
            assertFalse(Files.exists(video));
            assertEquals("episode", Files.readString(destination));
        } finally {
            server.stop(0);
            ConfigUtil.CONFIG.setDownloadToolHost(previousHost);
            ReflectionTestUtils.setField(MavenUtils.class, "version", previousVersion);
        }
    }
}
