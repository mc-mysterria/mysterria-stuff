package net.mysterria.stuff.domain.inventory;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class SlotMemoryTest {

    /** Like an item: a copy shares the data, an item written anew holds equal data of its own. */
    private record Item(Map<String, String> data) {
        private Item copy() {
            return new Item(data);
        }
    }

    @Test
    void anItemWrittenAnewSharesItsDataAgain() {
        Item now = new Item(Map.of("name", "Sword"));
        List<Item> known = new ArrayList<>(List.of(new Item(Map.of("name", "Sword"))));
        assertNotSame(now.data(), known.getFirst().data());
        SlotMemory.renew(known, slot -> now, Item::equals, Item::copy);
        assertSame(now.data(), known.getFirst().data());
    }

    @Test
    void aRealChangeIsLeftToTheServer() {
        Item before = new Item(Map.of("name", "Sword"));
        List<Item> known = new ArrayList<>(List.of(before));
        SlotMemory.renew(known, slot -> new Item(Map.of("name", "Axe")), Item::equals, Item::copy);
        assertEquals(List.of(before), known);
    }
}
