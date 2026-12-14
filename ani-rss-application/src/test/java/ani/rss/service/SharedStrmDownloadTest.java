package ani.rss.service;

import ani.rss.entity.Ani;
import ani.rss.entity.Item;
import ani.rss.util.other.ConfigUtil;
import ani.rss.util.other.TorrentUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;

class SharedStrmDownloadTest {
    @TempDir
    Path media;

    @Test
    void recognisesExistingEpisodeWithoutCloudFileMount() throws Exception {
        String cloudPath = "/115/Anime/Example/Season 01";
        Path season = Files.createDirectories(media.resolve("Anime/Example/Season 01"));
        Files.writeString(season.resolve("Example S01E01.(mkv).strm"),
                "https://openlist.example.test/d/115/Anime/a.mkv?sign=example");
        Files.writeString(season.resolve("Example S01E02.strm"), "not a link");

        DownloadService service = new DownloadService() {
            @Override
            public String getDownloadPath(Ani ani) {
                return cloudPath;
            }
        };
        ReflectionTestUtils.setField(service, "strmLibrary", new StrmLibrary(media.toString(), "/115", ""));
        var config = ConfigUtil.CONFIG;
        var oldTemplate = config.getDownloadPathTemplate();
        var oldRename = config.getRename();
        var oldFileExist = config.getFileExist();
        config.setDownloadPathTemplate(cloudPath).setRename(true).setFileExist(true);
        Ani ani = new Ani().setSeason(1).setOva(false);
        Item existing = new Item().setEpisode(1.0).setReName("Example S01E01");
        Item broken = new Item().setEpisode(2.0).setReName("Example S01E02");
        try (var torrents = mockStatic(TorrentUtil.class)) {
            assertTrue(service.itemDownloaded(ani, existing, false));
            assertFalse(service.itemDownloaded(ani, broken, false));
            torrents.verify(() -> TorrentUtil.saveTorrent(ani, existing));
        } finally {
            config.setDownloadPathTemplate(oldTemplate).setRename(oldRename).setFileExist(oldFileExist);
        }
    }
}
