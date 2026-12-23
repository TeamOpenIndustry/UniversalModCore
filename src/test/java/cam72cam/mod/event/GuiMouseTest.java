package cam72cam.mod.event;

import cam72cam.mod.event.ClientEvents.MouseGuiEvent;
import junit.framework.TestCase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

public class GuiMouseTest extends TestCase {
    public void testDragAndScrollBetweenFrames() {
        Object screen = new Object();
        ClientEvents.GuiMouse mouse = new ClientEvents.GuiMouse();
        List<MouseGuiEvent> events = new ArrayList<>();
        Function<MouseGuiEvent, Boolean> listener = event -> {
            events.add(event);
            return false;
        };
        ClientEvents.MOUSE_GUI.subscribe(listener);
        try {
            mouse.move(screen, 10, 20);
            mouse.move(screen, 10, 20);
            assertFalse(mouse.input(screen, 10, 20, 0, true, 0));
            assertFalse(mouse.input(screen, 40, 20, 0, false, 0));
            for (int delta : new int[]{120, 120, -240}) {
                assertFalse(mouse.input(screen, 40, 20, -1, false, delta));
            }
            mouse.move(screen, 40, 20);
            List<ClientEvents.MouseAction> actions = new ArrayList<>();
            for (MouseGuiEvent event : events) actions.add(event.action);
            assertEquals(Arrays.asList(ClientEvents.MouseAction.MOVE, ClientEvents.MouseAction.CLICK,
                    ClientEvents.MouseAction.MOVE, ClientEvents.MouseAction.RELEASE, ClientEvents.MouseAction.SCROLL,
                    ClientEvents.MouseAction.SCROLL, ClientEvents.MouseAction.SCROLL), actions);
            assertEquals(40, events.get(2).x);
            assertEquals(1.0, events.get(4).scroll, 0.0);
            assertEquals(1.0, events.get(5).scroll, 0.0);
            assertEquals(-2.0, events.get(6).scroll, 0.0);
        } finally {
            ClientEvents.MOUSE_GUI.callbacks.remove(listener);
        }
    }
}
