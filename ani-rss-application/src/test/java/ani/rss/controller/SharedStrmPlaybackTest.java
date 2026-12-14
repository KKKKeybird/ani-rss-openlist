package ani.rss.controller;

import ani.rss.entity.PlayItem;
import ani.rss.service.StrmLibrary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SharedStrmPlaybackTest {
    @TempDir
    Path media;

    @Test
    void mapsCloudPathAndListsSmallSignedVideoLink() throws Exception {
        StrmLibrary library = new StrmLibrary(media.toString(), "/115");
        var season = library.directory("/115/Anime/Example/Season 01").orElseThrow();
        Files.createDirectories(season.toPath());
        String url = "https://media.example.test/d/115/Anime/Example/S01E02.mkv?sign=example";
        Files.writeString(season.toPath().resolve("Example S01E02.(mkv).strm"), url + "\n");
        Files.writeString(season.toPath().resolve("Example S01E03.strm"), "javascript:example");
        assertTrue(library.directory("/115/../../escape").isEmpty());
        assertTrue(new StrmLibrary("", "/115").directory("/115/Anime").isEmpty());

        var entries = new PlayController().getPlayItem(season, true);
        assertEquals(1, entries.size());
        PlayItem item = entries.getFirst();
        assertEquals("mkv", item.getExtName());
        assertEquals(2.0, item.getEpisode());
        assertEquals(url, item.getStreamUrl());
        assertNull(item.getFilename());
        assertTrue(new PlayController().getPlayItem(season).isEmpty());
    }
}
