package ani.rss.util.other;

import ani.rss.commons.GsonStatic;
import ani.rss.commons.MavenUtils;
import ani.rss.controller.NotificationController;
import ani.rss.entity.Github;
import ani.rss.entity.NotificationConfig;
import ani.rss.enums.NotificationTypeEnum;
import ani.rss.service.GithubService;
import ani.rss.service.UpdateService;
import cn.hutool.crypto.digest.DigestUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.File;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Upstream333CompatibilityTest {
    @ParameterizedTest
    @CsvSource({
            "v3.3.3-openlist, false",
            "v3.3.3-openlist-r1, false",
            "v3.3.4-openlist, true"
    })
    void jarUpdateUsesForkReleaseAndComparesApplicationVersion(String tag, boolean available) {
        String url = "https://github.com/KKKKeybird/ani-rss-openlist/releases/download/" + tag + "/ani-rss.jar";
        var asset = new Github.Assets().setName("ani-rss.jar").setSize(128L)
                .setDigest("sha256:test-digest").setBrowserDownloadUrl(url);
        var github = spy(new GithubService());
        doReturn(Optional.of(new Github.Release().setTagName(tag).setAssets(List.of(asset))))
                .when(github).getLatest("KKKKeybird", "ani-rss-openlist");

        try (var maven = mockStatic(MavenUtils.class)) {
            maven.when(MavenUtils::getVersion).thenReturn("3.3.3");
            maven.when(MavenUtils::getCurrentFile)
                    .thenReturn(new MavenUtils.CurrentFile().setFile(new File("ani-rss.jar")));

            var about = new UpdateService(github).about();
            assertEquals(available, about.getUpdate());
            assertTrue(about.getAutoUpdate());
            assertEquals(tag.substring(1), about.getLatest());
            assertEquals(url, about.getDownloadUrl());
            verify(github).getLatest("KKKKeybird", "ani-rss-openlist");
        }
    }

    @Test
    void removedSystemNotificationIsRecognizedAndTestsReturnAnError() {
        var oldChannel = GsonStatic.fromJson("""
                {"notificationType":"SYSTEM","systemMsg":true}
                """, NotificationConfig.class);
        assertEquals(NotificationTypeEnum.SYSTEM, oldChannel.getNotificationType());
        assertFalse(NotificationUtil.NOTIFICATION_MAP.containsKey(NotificationTypeEnum.SYSTEM));
        assertEquals("该通知类型或插件已不受支持",
                new NotificationController().testNotification(oldChannel).getMessage());
    }

    @Test
    void legacySystemFieldStillParticipatesInExistingMailReceiptKey() {
        var legacyConfig = GsonStatic.fromJson("""
                {"notificationType":"MAIL","mailFrom":"test@example.test","systemMsg":false}
                """, com.google.gson.JsonObject.class);
        var restored = GsonStatic.fromJson(legacyConfig, NotificationConfig.class);
        String oldKey = DigestUtil.sha256Hex("2:" + GsonStatic.toJson(legacyConfig));
        assertEquals(oldKey, NotificationUtil.completionChannelKey(2, restored));
    }
}
