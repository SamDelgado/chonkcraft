package net.chonkbase.chonkcraft.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import net.chonkbase.chonkcraft.data.map.PudMap;
import net.chonkbase.chonkcraft.engine.map.GameMap;
import net.chonkbase.chonkcraft.engine.map.TileFlag;
import net.chonkbase.chonkcraft.engine.map.Tileset;
import net.chonkbase.chonkcraft.engine.unit.Unit;
import net.chonkbase.chonkcraft.engine.unit.UnitType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The player table a single-player Custom Scenario starts.
 *
 * <p>Before the Custom Scenario page a single-player map always started on
 * {@code forSoloGame}: the map's race, every slot the map leaves playable
 * filled with a computer, and the PUD's banks. The page changes three of those
 * things, and the risk is in what it must not change -- a player who presses
 * Start without touching anything has to get the game they always got, and a
 * slot the scenario closes has to be closed all the way: no bank, no units,
 * no computer player thinking for it.
 *
 * <p>The checks go through the world where they can, because the world is
 * where a wrong table shows: a race change that the map's placements do not
 * follow leaves the player commanding the other race's town hall, and a
 * closed slot the world still treats as a computer gets an AI.
 *
 * <p>The fixtures are deliberately uneven -- persons and computers
 * interleaved, an empty slot between them, the player not in slot nought --
 * because on a map of two persons side by side every slot-choosing rule
 * answers the same.
 */
class CustomScenarioPlayerTableTest {

    /**
     * Person at 0, computer at 1, nobody at 2, person at 3, computer at 4,
     * rescue at 5, neutral at 15. Every slot has a different PUD bank.
     */
    private static PudMap mixed() {
        PudMap.PlayerType[] slots = new PudMap.PlayerType[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(slots, PudMap.PlayerType.NOBODY);
        slots[0] = PudMap.PlayerType.PERSON;
        slots[1] = PudMap.PlayerType.COMPUTER;
        slots[3] = PudMap.PlayerType.PERSON;
        slots[4] = PudMap.PlayerType.COMPUTER;
        slots[5] = PudMap.PlayerType.RESCUE_PASSIVE;
        slots[15] = PudMap.PlayerType.NEUTRAL;
        PudMap.Race[] races = new PudMap.Race[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(races, PudMap.Race.HUMAN);
        races[1] = PudMap.Race.ORC;
        races[15] = PudMap.Race.NEUTRAL;
        return map(slots, races);
    }

    /** Computer at 0, the person at 1, another person at 2. */
    private static PudMap personSecond() {
        PudMap.PlayerType[] slots = new PudMap.PlayerType[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(slots, PudMap.PlayerType.NOBODY);
        slots[0] = PudMap.PlayerType.COMPUTER;
        slots[1] = PudMap.PlayerType.PERSON;
        slots[2] = PudMap.PlayerType.PERSON;
        slots[15] = PudMap.PlayerType.NEUTRAL;
        PudMap.Race[] races = new PudMap.Race[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(races, PudMap.Race.ORC);
        races[15] = PudMap.Race.NEUTRAL;
        return map(slots, races);
    }

    private static PudMap map(PudMap.PlayerType[] slots, PudMap.Race[] races) {
        int[] gold = new int[PudMap.PLAYER_MAX];
        int[] lumber = new int[PudMap.PLAYER_MAX];
        int[] oil = new int[PudMap.PLAYER_MAX];
        for (int i = 0; i < PudMap.PLAYER_MAX; i++) {
            gold[i] = 300 + i;
            lumber[i] = 200 + i;
            oil[i] = 100 + i;
        }
        return new PudMap("custom scenario", PudMap.Tileset.FOREST, 16, 16, new int[256],
                slots, races, gold, lumber, oil, new int[PudMap.PLAYER_MAX], null, null,
                List.of());
    }

    private static CustomScenario opponents(int count) {
        return CustomScenario.MAP_DEFAULT.withOpponents(OptionalInt.of(count));
    }

    private static UnitType type(String ident) {
        UnitType made = new UnitType(ident);
        made.setTileSize(1, 1);
        made.setBoxSize(31, 31);
        made.setHitPoints(40);
        made.setSpeed(10);
        made.setLandUnit(true);
        return made;
    }

    /** A world on grass, with the peasant and peon as each other's counterparts. */
    private static World world(Player[] players) {
        GameMap map = new GameMap(16, 16, new Tileset());
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                map.field(x, y).setFlags(TileFlag.LAND_ALLOWED);
            }
        }
        World world = new World(map, players);
        java.util.Map<String, UnitType> types = new java.util.LinkedHashMap<>();
        for (String ident : List.of("unit-peasant", "unit-peon")) {
            types.put(ident, type(ident));
        }
        world.setUnitTypes(types);
        world.setRaceEquivalents(Map.of("unit-peon", "unit-peasant"),
                Map.of("unit-peasant", "unit-peon"));
        return world;
    }

    @Test
    @DisplayName("a scenario left on map default starts the game the map list always started")
    void mapDefaultIsTheSoloGame() {
        for (PudMap map : List.of(mixed(), personSecond())) {
            Player[] solo = Player.forSoloGame(map);
            Player[] scenario = Player.forCustomScenario(map, CustomScenario.MAP_DEFAULT);
            for (int i = 0; i < Player.MAX; i++) {
                assertEquals(solo[i].type(), scenario[i].type(),
                        map.description() + ": slot " + i + " changed kind on map default");
                assertEquals(solo[i].race(), scenario[i].race(),
                        "slot " + i + " changed race on map default");
                for (UnitType.Resource resource : List.of(UnitType.Resource.GOLD,
                        UnitType.Resource.WOOD, UnitType.Resource.OIL)) {
                    assertEquals(solo[i].get(resource), scenario[i].get(resource),
                            "slot " + i + " started with a different " + resource
                                    + " bank on map default");
                }
            }
        }
    }

    @Test
    @DisplayName("choosing orc gives the player's slot orc pieces and leaves every other slot alone")
    void theChosenRaceIsThePlayersAndTheMapsPiecesFollowIt() {
        PudMap map = mixed();
        assertEquals(PudMap.Race.HUMAN, map.races()[0],
                "the fixture must put the player on a human slot or it proves nothing");
        World world = world(Player.forCustomScenario(map,
                CustomScenario.MAP_DEFAULT.withRace(PudMap.Race.ORC)));

        Unit players = world.createUnitForMap(world.registeredUnitType("unit-peasant"), 0, 2, 2);
        Unit computers = world.createUnitForMap(world.registeredUnitType("unit-peasant"), 3, 6, 6);

        assertNotNull(players, "the player's map worker was refused");
        assertEquals("unit-peon", players.type().ident(),
                "the map's human worker on the player's slot stayed human after choosing orc,"
                        + " which hands an orc player a peasant");
        assertEquals(PudMap.Race.ORC, world.player(0).race(), "the player's slot is not orc");
        assertNotNull(computers);
        assertEquals("unit-peasant", computers.type().ident(),
                "a computer's worker was converted by the player's race choice");
        assertEquals(PudMap.Race.HUMAN, world.player(3).race(),
                "another human slot's race moved with the player's");
    }

    @Test
    @DisplayName("choosing opponents keeps the player and fills that many other slots in slot order")
    void opponentsFillTheOtherPlayableSlotsInOrder() {
        PudMap map = mixed();
        assertEquals(3, Player.maxCustomOpponents(map),
                "two computers and a second person besides the player");

        Player[] two = Player.forCustomScenario(map, opponents(2));
        assertEquals(PudMap.PlayerType.PERSON, two[0].type(), "the player lost their seat");
        assertEquals(PudMap.PlayerType.COMPUTER, two[1].type(), "the first opponent");
        assertEquals(PudMap.PlayerType.NOBODY, two[2].type(),
                "an empty slot was opened by the opponent count");
        assertEquals(PudMap.PlayerType.COMPUTER, two[3].type(),
                "the second person slot is the second opponent");
        assertEquals(PudMap.PlayerType.NOBODY, two[4].type(),
                "a third opponent was seated when two were asked for");
        assertEquals(PudMap.PlayerType.RESCUE_PASSIVE, two[5].type(),
                "a rescue slot is not playable and the count must not touch it");
        assertEquals(PudMap.PlayerType.NEUTRAL, two[15].type());

        Player[] three = Player.forCustomScenario(map, opponents(3));
        assertEquals(PudMap.PlayerType.COMPUTER, three[4].type(),
                "the map's limit seats every playable slot");

        Player[] other = Player.forCustomScenario(personSecond(), opponents(1));
        assertEquals(PudMap.PlayerType.COMPUTER, other[0].type(),
                "slot nought comes before the player's slot and is the first opponent");
        assertEquals(PudMap.PlayerType.PERSON, other[1].type(),
                "the map's first person slot is the player's, wherever it is");
        assertEquals(PudMap.PlayerType.NOBODY, other[2].type());
    }

    @Test
    @DisplayName("a slot the scenario closes has no units, no bank and no computer player")
    void aClosedSlotIsClosedAllTheWay() {
        PudMap map = mixed();
        World world = world(Player.forCustomScenario(map, opponents(1)));

        assertNull(world.createUnitForMap(world.registeredUnitType("unit-peasant"), 4, 8, 8),
                "the map's units for a closed slot were placed");
        assertEquals(0, world.player(4).get(UnitType.Resource.GOLD),
                "a closed slot kept its bank");
        assertEquals(1, world.enableAiForComputerPlayers(), "one opponent, one computer player");
        assertEquals(Set.of(1), world.ais().keySet(),
                "the computer player is not the one opponent the scenario seated");
    }

    @Test
    @DisplayName("more opponents than the map has room for is refused")
    void tooManyOpponentsIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> Player.forCustomScenario(mixed(), opponents(4)),
                "a fourth opponent on a map with three other playable slots");
    }

    @Test
    @DisplayName("a resource preset is every active player's bank and nobody else's")
    void aResourcePresetReplacesActiveBanksOnly() {
        Player[] players = Player.forCustomScenario(mixed(), CustomScenario.MAP_DEFAULT
                .withResources(CustomScenario.StartingResources.HIGH));

        for (int active : List.of(0, 1, 3, 4)) {
            assertEquals(10000, players[active].get(UnitType.Resource.GOLD),
                    "slot " + active + " did not start on the high gold bank");
            assertEquals(5000, players[active].get(UnitType.Resource.WOOD),
                    "slot " + active + " did not start on the high lumber bank");
            assertEquals(5000, players[active].get(UnitType.Resource.OIL),
                    "slot " + active + " did not start on the high oil bank");
        }
        assertEquals(315, players[15].get(UnitType.Resource.GOLD),
                "the neutral slot's PUD bank was replaced by the preset");
        assertEquals(305, players[5].get(UnitType.Resource.GOLD),
                "the rescue slot's PUD bank was replaced by the preset");
        assertEquals(0, players[2].get(UnitType.Resource.GOLD),
                "an unused slot was handed a bank");

        Player[] low = Player.forCustomScenario(mixed(), CustomScenario.MAP_DEFAULT
                .withResources(CustomScenario.StartingResources.LOW));
        assertEquals(2100, low[0].get(UnitType.Resource.GOLD), "low gold");
        assertEquals(1100, low[0].get(UnitType.Resource.WOOD), "low lumber");
        assertEquals(1000, low[0].get(UnitType.Resource.OIL), "low oil");
    }

    @Test
    @DisplayName("a solo scenario keeps a poor map poor; the network floor is not applied")
    void mapDefaultResourcesApplyNoNetworkFloor() {
        Player[] players = Player.forCustomScenario(mixed(), opponents(1));

        assertEquals(300, players[0].get(UnitType.Resource.GOLD),
                "the player's PUD gold was raised: the 2,100 floor is a network rule");
        assertEquals(301, players[1].get(UnitType.Resource.GOLD),
                "the opponent's PUD gold was raised");
    }

    @Test
    @DisplayName("a race cannot be chosen on a map with no seat for the player")
    void aRaceNeedsAPersonSlot() {
        PudMap.PlayerType[] slots = new PudMap.PlayerType[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(slots, PudMap.PlayerType.NOBODY);
        slots[0] = PudMap.PlayerType.COMPUTER;
        slots[1] = PudMap.PlayerType.COMPUTER;
        PudMap.Race[] races = new PudMap.Race[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(races, PudMap.Race.HUMAN);
        PudMap computersOnly = map(slots, races);

        assertEquals(0, Player.maxCustomOpponents(computersOnly),
                "a map with no person slot has no seat to keep, so no count to choose");
        assertThrows(IllegalArgumentException.class,
                () -> Player.forCustomScenario(computersOnly,
                        CustomScenario.MAP_DEFAULT.withRace(PudMap.Race.ORC)),
                "an orc choice with nowhere to go would be silently dropped");
    }
}
