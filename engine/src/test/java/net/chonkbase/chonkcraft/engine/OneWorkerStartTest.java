package net.chonkbase.chonkcraft.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import net.chonkbase.chonkcraft.data.map.PudMap;
import net.chonkbase.chonkcraft.data.map.PudUnitTypes;
import net.chonkbase.chonkcraft.engine.map.GameMap;
import net.chonkbase.chonkcraft.engine.map.TileFlag;
import net.chonkbase.chonkcraft.engine.map.Tileset;
import net.chonkbase.chonkcraft.engine.unit.Unit;
import net.chonkbase.chonkcraft.engine.unit.UnitType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The Custom Scenario's "One Peasant Only" start.
 *
 * <p>Every active slot -- the player and each computer -- loses the base the
 * map gives it and starts instead with one worker of its own race at its
 * start location. What must not go with the base is everything that is not
 * a player's: the gold mines the worker is meant to mine, the critters, and
 * whatever a neutral or rescue slot owns. A map-default start must place
 * exactly what the map places.
 *
 * <p>The fixture map is uneven on purpose: an orc computer whose start
 * square has a critter on it, a computer slot with no start location at all,
 * a rescue slot with an army, and a gold mine the map files under the
 * player's own slot.
 */
class OneWorkerStartTest {

    private static final int SIZE = 16;

    /**
     * Person (human) at 0, computer (orc) at 1, computer (human) at 2,
     * passive rescue at 3, neutral at 15.
     */
    private static PudMap pud() {
        PudMap.PlayerType[] slots = new PudMap.PlayerType[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(slots, PudMap.PlayerType.NOBODY);
        slots[0] = PudMap.PlayerType.PERSON;
        slots[1] = PudMap.PlayerType.COMPUTER;
        slots[2] = PudMap.PlayerType.COMPUTER;
        slots[3] = PudMap.PlayerType.RESCUE_PASSIVE;
        slots[15] = PudMap.PlayerType.NEUTRAL;
        PudMap.Race[] races = new PudMap.Race[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(races, PudMap.Race.HUMAN);
        races[1] = PudMap.Race.ORC;
        races[15] = PudMap.Race.NEUTRAL;
        int[] bank = new int[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(bank, 1000);
        List<PudMap.PudUnit> units = List.of(
                unit("unit-critter", 15, 12, 12),
                unit("unit-human-start-location", 0, 2, 2),
                unit("unit-town-hall", 0, 4, 4),
                unit("unit-peasant", 0, 5, 5),
                unit("unit-footman", 0, 6, 6),
                unit("unit-gold-mine", 0, 14, 2),
                unit("unit-orc-start-location", 1, 12, 12),
                unit("unit-grunt", 1, 12, 9),
                unit("unit-peon", 1, 13, 13),
                unit("unit-footman", 2, 2, 13),
                unit("unit-peasant", 2, 3, 13),
                unit("unit-footman", 3, 8, 8),
                unit("unit-gold-mine", 15, 3, 2));
        return new PudMap("one worker", PudMap.Tileset.FOREST, SIZE, SIZE, new int[SIZE * SIZE],
                slots, races, bank, bank, bank, new int[PudMap.PLAYER_MAX], null, null, units);
    }

    private static PudMap.PudUnit unit(String ident, int player, int x, int y) {
        int code = PudUnitTypes.code(ident);
        assertTrue(code >= 0, "no PUD code for " + ident);
        return new PudMap.PudUnit(x, y, code, player, 0);
    }

    private static UnitType type(String ident, boolean building) {
        UnitType made = new UnitType(ident);
        made.setTileSize(1, 1);
        made.setBoxSize(31, 31);
        made.setHitPoints(40);
        made.setBuilding(building);
        made.setLandUnit(!building);
        if (!building) {
            made.setSpeed(10);
        }
        return made;
    }

    /** A world of open grass on the scenario's player table. */
    private static World world(PudMap map, CustomScenario scenario) {
        GameMap ground = new GameMap(SIZE, SIZE, new Tileset());
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                ground.field(x, y).setFlags(TileFlag.LAND_ALLOWED);
            }
        }
        World world = new World(ground, Player.forCustomScenario(map, scenario));
        Map<String, UnitType> types = new java.util.LinkedHashMap<>();
        for (String ident : List.of("unit-peasant", "unit-peon", "unit-footman", "unit-grunt",
                "unit-critter")) {
            types.put(ident, type(ident, false));
        }
        for (String ident : List.of("unit-town-hall", "unit-gold-mine")) {
            types.put(ident, type(ident, true));
        }
        world.setUnitTypes(types);
        world.setRaceEquivalents(Map.of("unit-peon", "unit-peasant", "unit-grunt", "unit-footman"),
                Map.of("unit-peasant", "unit-peon", "unit-footman", "unit-grunt"));
        return world;
    }

    private static World start(CustomScenario scenario) {
        PudMap map = pud();
        World world = world(map, scenario);
        GameData.populate(world, map, scenario, ident -> null);
        return world;
    }

    private static final CustomScenario ONE_WORKER =
            CustomScenario.MAP_DEFAULT.withUnits(CustomScenario.StartingUnits.ONE_WORKER);

    private static List<Unit> owned(World world, int player) {
        List<Unit> found = new ArrayList<>();
        for (Unit unit : world.unitsSnapshot()) {
            if (unit.player() == player) {
                found.add(unit);
            }
        }
        return found;
    }

    private static String describe(List<Unit> units) {
        return units.stream().map(u -> u.type().ident() + "@" + u.tileX() + "," + u.tileY())
                .toList().toString();
    }

    @Test
    @DisplayName("the player starts with one peasant on their start location and nothing else")
    void thePlayerStartsWithOnePeasantAtTheirStart() {
        World world = start(ONE_WORKER);
        List<Unit> mine = owned(world, 0).stream()
                .filter(unit -> !unit.type().ident().equals("unit-gold-mine")).toList();

        assertEquals(1, mine.size(), "the player's units: " + describe(mine));
        assertEquals("unit-peasant", mine.getFirst().type().ident(),
                "a human player's lone worker is not a peasant");
        assertEquals(2, mine.getFirst().tileX(), "the worker is not on the start location");
        assertEquals(2, mine.getFirst().tileY(), "the worker is not on the start location");
    }

    @Test
    @DisplayName("an orc computer starts with one peon, stepped off a start square something stands on")
    void anOrcComputerStartsWithOnePeonBesideItsStart() {
        World world = start(ONE_WORKER);
        List<Unit> computers = owned(world, 1);

        assertEquals(1, computers.size(), "the orc computer's units: " + describe(computers));
        Unit peon = computers.getFirst();
        assertEquals("unit-peon", peon.type().ident(), "an orc computer was not given a peon");
        assertTrue(Math.abs(peon.tileX() - 12) <= 1 && Math.abs(peon.tileY() - 12) <= 1,
                "the peon was put down away from its start location: " + describe(computers));
        assertNotEquals(List.of(12, 12), List.of(peon.tileX(), peon.tileY()),
                "the peon was stacked on the critter standing on its start location");
    }

    @Test
    @DisplayName("a computer with no start location gets its worker where its first unit stood")
    void aSlotWithNoStartLocationUsesItsFirstUnit() {
        World world = start(ONE_WORKER);
        List<Unit> computers = owned(world, 2);

        assertEquals(1, computers.size(), "the second computer's units: " + describe(computers));
        assertEquals("unit-peasant", computers.getFirst().type().ident());
        assertEquals(List.of(2, 13), List.of(computers.getFirst().tileX(),
                computers.getFirst().tileY()), "the worker is not where the slot's base began");
    }

    @Test
    @DisplayName("gold mines, critters and the rescue slot's army are left where the map put them")
    void neutralPiecesAndRescueSlotsAreUntouched() {
        World world = start(ONE_WORKER);

        assertEquals("[unit-footman@8,8]", describe(owned(world, 3)),
                "the rescue slot lost the army the map gave it");
        List<String> neutral = owned(world, 15).stream()
                .map(u -> u.type().ident()).sorted().toList();
        assertEquals(List.of("unit-critter", "unit-gold-mine"), neutral,
                "the neutral mine or critter went missing");
        assertTrue(owned(world, 0).stream()
                        .anyMatch(u -> u.type().ident().equals("unit-gold-mine")),
                "a gold mine the map files under the player's slot was taken away with the base,"
                        + " which leaves the lone worker with less to mine");
    }

    @Test
    @DisplayName("an orc player on one worker gets a peon")
    void theChosenRaceDecidesTheWorker() {
        World world = start(ONE_WORKER.withRace(PudMap.Race.ORC));
        List<Unit> mine = owned(world, 0).stream()
                .filter(unit -> !unit.type().ident().equals("unit-gold-mine")).toList();

        assertEquals(1, mine.size(), "the player's units: " + describe(mine));
        assertEquals("unit-peon", mine.getFirst().type().ident(),
                "an orc player was handed a peasant");
    }

    @Test
    @DisplayName("a slot the opponent count closes gets no worker")
    void aClosedSlotGetsNoWorker() {
        World world = start(ONE_WORKER.withOpponents(OptionalInt.of(1)));

        assertEquals(1, owned(world, 1).size(), "the one opponent lost its worker");
        assertEquals(List.of(), owned(world, 2),
                "a slot the scenario closed was given a worker");
    }

    @Test
    @DisplayName("map default units place exactly what the map places")
    void mapDefaultPlacesTheMapsUnits() {
        PudMap map = pud();
        List<String> expected = new ArrayList<>();
        for (PudMap.PudUnit entry : map.units()) {
            if (!PudUnitTypes.isStartLocation(entry.type())) {
                expected.add(entry.player() + ":" + entry.typeName() + "@"
                        + entry.x() + "," + entry.y());
            }
        }
        assertEquals(11, expected.size(), "the fixture's placed units");

        for (CustomScenario scenario : List.of(CustomScenario.MAP_DEFAULT,
                CustomScenario.MAP_DEFAULT.withResources(CustomScenario.StartingResources.HIGH))) {
            World world = start(scenario);
            List<String> placed = world.unitsSnapshot().stream()
                    .map(u -> u.player() + ":" + u.type().ident() + "@" + u.tileX() + "," + u.tileY())
                    .toList();
            assertEquals(expected, placed,
                    "a scenario that keeps the map's units placed something else: " + scenario);
        }
    }
}
