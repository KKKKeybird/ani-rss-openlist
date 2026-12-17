package ani.rss.controller;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConfigControllerTest {
    @Test
    void pingReturnsStableProcessIdInData() {
        ConfigController controller = new ConfigController();
        var response = controller.ping();
        assertEquals(200, response.getCode());
        assertEquals("success", response.getMessage());
        String instanceId = response.getData();
        assertEquals(instanceId, UUID.fromString(instanceId).toString());
        assertEquals(instanceId, new ConfigController().ping().getData());
    }
}
