package ani.rss.util.other;

import ani.rss.entity.dto.RssSourceGroupQueryDTO;
import ani.rss.entity.dto.RssSourceQueryDTO;
import ani.rss.entity.source.RssSourceCatalog;
import ani.rss.entity.source.RssSourceGroup;
import ani.rss.enums.RssSourceTypeEnum;
import ani.rss.mcp.AniMcpTools;
import ani.rss.service.RssSourceProvider;
import ani.rss.service.RssSourceService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Upstream339CompatibilityTest {
    @Test
    void unifiedSourceAndMcpQueriesRouteLegacyAliasesToTheSameProvider() {
        var provider = mock(RssSourceProvider.class);
        when(provider.type()).thenReturn(RssSourceTypeEnum.ANIBT);
        var query = new RssSourceQueryDTO().setSource("ani-bt").setText("test");
        var catalog = new RssSourceCatalog().setSource("anibt").setRssType("ani-bt");
        when(provider.listCatalog(query)).thenReturn(catalog);
        var groupsQuery = new RssSourceGroupQueryDTO().setSource("anibt").setId("123");
        var groups = List.of(new RssSourceGroup());
        when(provider.listGroups(groupsQuery)).thenReturn(groups);
        var service = new RssSourceService(List.of(provider));
        var tools = new AniMcpTools();
        ReflectionTestUtils.setField(tools, "rssSourceService", service);

        assertSame(catalog, service.list(query));
        assertSame(catalog, tools.searchRssSource(query));
        assertEquals(groups, tools.getRssSourceGroups(groupsQuery));
        verify(provider, times(2)).listCatalog(query);
        verify(provider).listGroups(groupsQuery);
    }

    @Test
    void invalidUnifiedSourceQueryCannotInvokeProvider() {
        var provider = mock(RssSourceProvider.class);
        when(provider.type()).thenReturn(RssSourceTypeEnum.MIKAN);
        var service = new RssSourceService(List.of(provider));
        assertThrows(IllegalArgumentException.class,
                () -> service.list(new RssSourceQueryDTO().setSource("OpenList")));
        assertThrows(IllegalArgumentException.class,
                () -> service.getGroups(new RssSourceGroupQueryDTO().setSource("mikan").setId("")));
        verify(provider, never()).listCatalog(any());
        verify(provider, never()).listGroups(any());
    }
}
