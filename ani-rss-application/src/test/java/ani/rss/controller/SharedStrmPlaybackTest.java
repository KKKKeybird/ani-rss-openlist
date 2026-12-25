package ani.rss.controller;

import ani.rss.entity.Ani;
import ani.rss.entity.PlayItem;
import ani.rss.service.DownloadService;
import ani.rss.service.PlayService;
import ani.rss.util.other.AniUtil;
import org.mockito.Mockito;
import ani.rss.service.StrmLibrary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SharedStrmPlaybackTest {
    @TempDir
    Path media;

    @Test
    void mapsCloudPathAndListsSmallSignedVideoLink() throws Exception {
        StrmLibrary library = new StrmLibrary(media.toString(), "/115", "https://media.example.test");
        var season = library.directory("/115/Anime/Example/Season 01").orElseThrow();
        Files.createDirectories(season.toPath());
        String url = "https://media.example.test/d/115/Anime/Example/S01E02.mkv?sign=example";
        Files.writeString(season.toPath().resolve("Example S01E02.(mkv).strm"), url + "\n");
        Files.writeString(season.toPath().resolve("Example S01E03.strm"), "javascript:example");
        assertTrue(library.directory("/115/../../escape").isEmpty());
        assertTrue(new StrmLibrary("", "/115", "").directory("/115/Anime").isEmpty());

        var downloads = Mockito.mock(DownloadService.class);
        Ani ani = new Ani().setId("shared-test").setTitle("Example").setSeason(1).setOva(false)
                .setReleaseDate(null);
        Mockito.when(downloads.getDownloadPath(ani)).thenReturn("/115/Anime/Example/Season 01");
        var controller = new PlayController(new PlayService(downloads, library));
        AniUtil.ANI_LIST.add(ani);
        try {
            verifySharedPlayback(controller, ani, library, url);
            assertTrue(new PlayService(downloads, library).scanPlayItems(season).isEmpty());
        } finally {
            AniUtil.ANI_LIST.remove(ani);
        }
    }

    private void verifySharedPlayback(PlayController controller, Ani ani, StrmLibrary library, String url) {
        var entries = controller.playList(ani).getData();
        var detail = controller.playDetail(ani).getData();
        assertEquals(entries, detail.getItems());
        assertEquals(ani.getTitle(), detail.getTitle());
        assertEquals(1, entries.size());
        PlayItem item = entries.getFirst();
        assertEquals("mkv", item.getExtName());
        assertEquals(2.0, item.getEpisode());
        assertEquals(url, item.getStreamUrl());
        assertNull(item.getFilename());
        assertEquals("https://media.example.test/p/115/Anime/Example/S01E02.mkv?sign=example&force=1",
                item.getBrowserStreamUrl());
        URI external = URI.create("https://other.example.test/d/115/video.mkv?sign=example");
        assertEquals(external, library.browserUrl(external));
    }
}
