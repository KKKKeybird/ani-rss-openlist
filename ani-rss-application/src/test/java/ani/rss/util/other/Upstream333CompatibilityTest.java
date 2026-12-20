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

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Upstream333CompatibilityTest {
    @ParameterizedTest
    @CsvSource({
            "v4.1.0-openlist, false",
            "v4.1.0-openlist-r1, false",
            "v4.1.1-openlist, true"
    })
    void jarUpdateUsesForkReleaseAndComparesApplicationVersion(String tag, boolean available) {
        String url = "https://github.com/KKKKeybird/ani-rss-openlist/releases/download/" + tag + "/ani-rss.jar";
        var asset = new Github.Assets().setName("ani-rss.jar").setSize(128L)
                .setDigest("sha256:test-digest").setBrowserDownloadUrl(url);
        var github = spy(new GithubService());
        doReturn(Optional.of(new Github.Release().setTagName(tag).setAssets(List.of(asset))))
                .when(github).getLatest("KKKKeybird", "ani-rss-openlist");

        try (var maven = mockStatic(MavenUtils.class)) {
            maven.when(MavenUtils::getVersion).thenReturn("4.1.0");
            var update = new UpdateService(github).checkUpdate();
            assertEquals(available, update.getUpdate());
            assertEquals(tag.substring(1), update.getLatest());
            assertEquals(url, update.getDownloadUrl());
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
    void legacyBuiltInNotificationSettingsStillLoadWithRegisteredHandlers() {
        var shell = GsonStatic.fromJson("""
                {"notificationType":"SHELL","shell":"example","aliveLimit":25}
                """, NotificationConfig.class);
        var move = GsonStatic.fromJson("""
                {"notificationType":"FILE_MOVE","fileMoveTarget":"/library","fileMoveCopyModel":true}
                """, NotificationConfig.class);
        var upload = GsonStatic.fromJson("""
                {"notificationType":"OPEN_LIST_UPLOAD","openListUploadHost":"https://openlist.example.test",
                 "openListUploadPath":"/uploads"}
                """, NotificationConfig.class);

        assertEquals("example", shell.getShell());
        assertEquals(25, shell.getAliveLimit());
        assertEquals("/library", move.getFileMoveTarget());
        assertTrue(move.getFileMoveCopyModel());
        assertEquals("/uploads", upload.getOpenListUploadPath());
        for (var config : List.of(shell, move, upload)) {
            assertNotNull(NotificationUtil.NOTIFICATION_MAP.get(config.getNotificationType()));
        }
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
