package net.chonkbase.chonkcraft.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.chonkbase.chonkcraft.data.map.PudMap;
import net.chonkbase.chonkcraft.engine.map.GameMap;
import net.chonkbase.chonkcraft.engine.map.Tileset;
import net.chonkbase.chonkcraft.engine.map.TilesetCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The Custom Scenario's tileset override.
 *
 * <p>Drawing a map in another tileset is only a change of scenery if every
 * square is still the same kind of ground: water that was water, forest that
 * can still be cut, a wall that can still be knocked down, and nothing that
 * turns into an undefined square nobody can walk on or see. The native tile
 * tables agree on all but twelve codes -- picture variants of solid water and
 * coast -- so the sweep here runs every code each tileset defines through
 * every other tileset and compares the squares the game builds.
 */
class TilesetOverrideTest {

    /** A one-row map holding every code the tileset defines, in code order. */
    private static PudMap everyCode(PudMap.Tileset which) {
        Tileset own = TilesetCatalog.create(which).tileset();
        List<Integer> codes = new ArrayList<>();
        for (int code = 0; code < own.tileCount(); code++) {
            if (own.tile(code).isDefined()) {
                codes.add(code);
            }
        }
        int[] tiles = codes.stream().mapToInt(Integer::intValue).toArray();
        PudMap.PlayerType[] slots = new PudMap.PlayerType[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(slots, PudMap.PlayerType.NOBODY);
        slots[0] = PudMap.PlayerType.PERSON;
        PudMap.Race[] races = new PudMap.Race[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(races, PudMap.Race.HUMAN);
        int[] bank = new int[PudMap.PLAYER_MAX];
        return new PudMap("every code", which, tiles.length, 1, tiles, slots, races,
                bank, bank, bank, new int[PudMap.PLAYER_MAX], null, null, List.of());
    }

    private static GameMap ground(PudMap map) {
        return GameMap.from(map, TilesetCatalog.create(map.tileset()).tileset());
    }

    @Test
    @DisplayName("every square keeps its kind of ground when the map is drawn in another tileset")
    void everySquareKeepsItsGroundInEveryTileset() {
        int compared = 0;
        int substituted = 0;
        for (PudMap.Tileset from : PudMap.Tileset.values()) {
            PudMap original = everyCode(from);
            GameMap before = ground(original);
            for (PudMap.Tileset to : PudMap.Tileset.values()) {
                PudMap redrawn = CustomScenario.MAP_DEFAULT.withTileset(to).applyTo(original);
                assertEquals(to, redrawn.tileset(), "the map was not put in " + to);
                GameMap after = ground(redrawn);
                for (int x = 0; x < original.width(); x++) {
                    String where = from + " code 0x" + Integer.toHexString(original.tileAt(x, 0))
                            + " drawn in " + to;
                    assertTrue(after.tileset().tile(after.field(x, 0).tile()).isDefined(),
                            where + " became an undefined square");
                    assertEquals(before.field(x, 0).flags(), after.field(x, 0).flags(),
                            where + " changed what can stand, sail or chop there");
                    assertEquals(before.field(x, 0).value(), after.field(x, 0).value(),
                            where + " changed the wood or wall it holds");
                    if (redrawn.tileAt(x, 0) != original.tileAt(x, 0)) {
                        substituted++;
                    }
                    compared++;
                }
            }
        }
        assertTrue(compared > 4 * 4 * 400, "the sweep compared only " + compared + " squares");
        // Winter and wasteland each draw eight water variants forest and swamp
        // lack, and forest, winter and wasteland four coast variants swamp
        // lacks: 8 + 8 into forest, 12 + 12 into swamp, 4 from forest.
        assertEquals(44, substituted,
                "a different number of squares needed another variant than the tables say");
    }

    @Test
    @DisplayName("a scenario that keeps the map's tileset leaves the map exactly as it was read")
    void theMapsOwnTilesetLeavesTheMapAlone() {
        PudMap original = everyCode(PudMap.Tileset.WINTER);
        assertSame(original, CustomScenario.MAP_DEFAULT.applyTo(original),
                "a map-default scenario touched the map");
        assertSame(original,
                CustomScenario.MAP_DEFAULT.withTileset(PudMap.Tileset.WINTER).applyTo(original),
                "naming the map's own tileset touched the map");
        assertFalse(CustomScenario.MAP_DEFAULT.withTileset(PudMap.Tileset.WINTER).isMapDefault(),
                "a named tileset is a choice the save must carry");
    }
}
