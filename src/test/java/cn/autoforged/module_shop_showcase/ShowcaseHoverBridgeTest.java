package cn.autoforged.module_shop_showcase;

import cn.autoforged.module_shop_showcase.client.HoverBridge;
import org.junit.jupiter.api.Test;
import static cn.autoforged.module_shop_showcase.client.HoverBridge.State.*;
import static org.junit.jupiter.api.Assertions.*;

class ShowcaseHoverBridgeTest {
    private final HoverBridge bridge = new HoverBridge();

    @Test void geometry() {
        assertTrue(HoverBridge.inside(5,6,0,5,10,0,10));
        assertTrue(HoverBridge.inside(5,6,10,5,0,0,10));
        assertFalse(HoverBridge.inside(5,9,0,5,10,0,10));
        assertFalse(HoverBridge.inside(-1,5,0,5,10,0,10));
        assertTrue(HoverBridge.inside(10,10,0,5,10,0,10));
    }

    private void open() {
        assertEquals(IDLE,bridge.state());
        bridge.move(0,true,false,0,5,10,0,10);
        bridge.move(299,true,false,0,5,10,0,10);
        assertEquals(PENDING,bridge.state());
        bridge.move(300,true,false,0,5,10,0,10);
        assertEquals(HOVER_OPEN,bridge.state());
        bridge.move(310,false,false,5,5,10,0,10);
        assertEquals(BRIDGE,bridge.state());
    }

    @Test void walkAndEscape() {
        open();
        bridge.move(450,false,true,11,5,10,0,10);
        assertEquals(IN_POPOVER,bridge.state());
        bridge.enlarge();
        assertEquals(LIGHTBOX,bridge.state());
        bridge.escape();
        assertEquals(IN_POPOVER,bridge.state());
        bridge.escape();
        assertEquals(IDLE,bridge.state());
    }

    @Test void expires() {
        open();
        bridge.move(561,false,false,6,5,10,0,10);
        assertEquals(IDLE,bridge.state());
    }
}
