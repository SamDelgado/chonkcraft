package net.chonkbase.chonkcraft.engine.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.io.StringWriter;
import java.util.List;
import java.util.OptionalInt;
import net.chonkbase.chonkcraft.data.map.PudMap;
import net.chonkbase.chonkcraft.engine.CustomScenario;
import net.chonkbase.chonkcraft.engine.Player;
import net.chonkbase.chonkcraft.engine.World;
import net.chonkbase.chonkcraft.engine.map.GameMap;
import net.chonkbase.chonkcraft.engine.map.Tileset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * A Custom Scenario survives being saved and loaded.
 *
 * <p>A skirmish save does not record the player table. Loading rebuilds it
 * from the map, which is right for a game the map's own settings started and
 * wrong for one the Custom Scenario page changed: the map does not know which
 * slots the scenario closed or which race the player took. Rebuilt from the
 * map, a closed computer slot came back as a computer -- with a computer
 * player and no units -- and an orc player came back on a human slot.
 *
 * <p>These read the scenario back the way the desktop's load does, through
 * {@code LoadGame.customScenario}, and rebuild the table from it, because the
 * part that was missing was the reading: a scenario that is written and never
 * consulted passes any test that only looks at the file.
 */
class CustomScenarioSaveTest {

    /** Person at 0, computers at 1 and 2, neutral at 15; every slot human. */
    private static PudMap pud() {
        PudMap.PlayerType[] slots = new PudMap.PlayerType[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(slots, PudMap.PlayerType.NOBODY);
        slots[0] = PudMap.PlayerType.PERSON;
        slots[1] = PudMap.PlayerType.COMPUTER;
        slots[2] = PudMap.PlayerType.COMPUTER;
        slots[15] = PudMap.PlayerType.NEUTRAL;
        PudMap.Race[] races = new PudMap.Race[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(races, PudMap.Race.HUMAN);
        races[15] = PudMap.Race.NEUTRAL;
        int[] bank = new int[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(bank, 500);
        return new PudMap("three seats", PudMap.Tileset.FOREST, 8, 8, new int[64],
                slots, races, bank, bank, bank, new int[PudMap.PLAYER_MAX], null, null,
                List.of());
    }

    private static final CustomScenario ORC_AGAINST_ONE = new CustomScenario(
            PudMap.Race.ORC, OptionalInt.of(1), CustomScenario.StartingResources.HIGH);

    private static String save(World world, CustomScenario scenario) throws IOException {
        StringWriter out = new StringWriter();
        SaveGame.writeCustomScenario(world, "three seats.pud", scenario, out);
        return out.toString();
    }

    private static World world(Player[] players) {
        return new World(new GameMap(8, 8, new Tileset()), players);
    }

    @Test
    @DisplayName("a loaded custom scenario has the same players it was saved with")
    void theSavedScenarioRebuildsTheSamePlayerTable() throws IOException {
        PudMap map = pud();
        World played = world(Player.forCustomScenario(map, ORC_AGAINST_ONE));
        String script = save(played, ORC_AGAINST_ONE);

        CustomScenario read = LoadGame.customScenario(script);
        assertEquals(ORC_AGAINST_ONE, read, "the save did not carry the scenario back");

        World loaded = world(Player.forCustomScenario(map, read));
        LoadGame.apply(loaded, script, java.util.Map.of());
        for (int i = 0; i < Player.MAX; i++) {
            assertEquals(played.player(i).type(), loaded.player(i).type(),
                    "slot " + i + " came back as a different kind of player");
            assertEquals(played.player(i).race(), loaded.player(i).race(),
                    "slot " + i + " came back as a different race");
        }
        assertEquals(1, loaded.enableAiForComputerPlayers(),
                "the closed slot was given a computer player on load");
    }

    @Test
    @DisplayName("rebuilt from the map alone, the closed slot comes back as a computer")
    void theMapAloneRevivesTheClosedSlot() throws IOException {
        // The load path this replaces, kept to prove the check above can tell
        // the two apart: without the scenario the map's own table is used, and
        // the slot the player closed is a computer again.
        PudMap map = pud();
        World played = world(Player.forCustomScenario(map, ORC_AGAINST_ONE));
        assertEquals(PudMap.PlayerType.NOBODY, played.player(2).type(),
                "the fixture must close a slot the map declares a computer");

        World fromMap = world(Player.from(map));
        LoadGame.apply(fromMap, save(played, ORC_AGAINST_ONE), java.util.Map.of());

        assertEquals(PudMap.PlayerType.COMPUTER, fromMap.player(2).type(),
                "the map's table no longer revives the closed slot, so the test above"
                        + " cannot tell the scenario was what restored it");
        assertEquals(PudMap.Race.HUMAN, fromMap.player(0).race(),
                "the map's table no longer loses the player's race");
    }

    /** Three person slots and a neutral, as a multiplayer map draws them. */
    private static PudMap multiplayerPud() {
        PudMap.PlayerType[] slots = new PudMap.PlayerType[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(slots, PudMap.PlayerType.NOBODY);
        slots[0] = PudMap.PlayerType.PERSON;
        slots[1] = PudMap.PlayerType.PERSON;
        slots[2] = PudMap.PlayerType.PERSON;
        slots[15] = PudMap.PlayerType.NEUTRAL;
        PudMap.Race[] races = new PudMap.Race[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(races, PudMap.Race.ORC);
        races[15] = PudMap.Race.NEUTRAL;
        int[] bank = new int[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(bank, 2000);
        return new PudMap("three people", PudMap.Tileset.FOREST, 8, 8, new int[64],
                slots, races, bank, bank, bank, new int[PudMap.PLAYER_MAX], null, null,
                List.of());
    }

    @Test
    @DisplayName("a plain skirmish on a multiplayer map loads with its computer opponents still playing")
    void aPlainSkirmishSaveKeepsItsComputerOpponents() throws IOException {
        PudMap map = multiplayerPud();
        // A skirmish from the map list starts on the solo rule: the first
        // person plays and the other people become computers.
        World played = world(Player.forSoloGame(map));
        assertEquals(2, played.enableAiForComputerPlayers(),
                "the fixture must start a skirmish against the map's two other people");
        StringWriter out = new StringWriter();
        SaveGame.write(played, "three people.pud", null, 0, out);
        String script = out.toString();

        World loaded = world(Player.forSkirmish(map, LoadGame.customScenario(script)));
        LoadGame.apply(loaded, script, java.util.Map.of());
        for (int i = 0; i < Player.MAX; i++) {
            assertEquals(played.player(i).type(), loaded.player(i).type(),
                    "slot " + i + " came back as a different kind of player");
        }
        assertEquals(2, loaded.enableAiForComputerPlayers(),
                "a loaded skirmish lost computer opponents it was saved with");

        // The campaign rule the load used to ask: it closes every person slot
        // after the first, which is what turned these two opponents into
        // nobody. Kept so the check above is known to tell the two apart.
        World campaignRule = world(Player.from(map));
        assertEquals(PudMap.PlayerType.NOBODY, campaignRule.player(1).type(),
                "the campaign rule no longer closes the second person, so the check above"
                        + " cannot tell the skirmish table was what restored the opponents");
    }

    @Test
    @DisplayName("a map-default skirmish saves exactly as it did before scenarios")
    void aMapDefaultScenarioWritesThePlainSave() throws IOException {
        World world = world(Player.forSoloGame(pud()));
        String withDefault = save(world, CustomScenario.MAP_DEFAULT);
        StringWriter plain = new StringWriter();
        SaveGame.write(world, "three seats.pud", null, 0, plain);

        assertEquals(plain.toString(), withDefault,
                "a map-default scenario changed the save document");
        assertNull(LoadGame.customScenario(withDefault),
                "a plain skirmish save reads back as a custom scenario");
    }

    @Test
    @DisplayName("only the settings that were changed are written, and the rest read back as map default")
    void unchangedSettingsReadBackAsMapDefault() throws IOException {
        CustomScenario onlyResources = CustomScenario.MAP_DEFAULT
                .withResources(CustomScenario.StartingResources.LOW);
        PudMap map = pud();
        World world = world(Player.forCustomScenario(map, onlyResources));

        assertEquals(onlyResources, LoadGame.customScenario(save(world, onlyResources)),
                "a resources-only scenario read back with a race or an opponent count");
    }

    @Test
    @DisplayName("a one-worker start is remembered by the save, alone or beside the other settings")
    void aOneWorkerStartSurvivesTheSave() throws IOException {
        PudMap map = pud();
        CustomScenario onlyUnits = CustomScenario.MAP_DEFAULT
                .withUnits(CustomScenario.StartingUnits.ONE_WORKER);
        assertEquals(onlyUnits, LoadGame.customScenario(
                        save(world(Player.forCustomScenario(map, onlyUnits)), onlyUnits)),
                "a save of a one-worker start read back as the map's own units");

        CustomScenario everything = ORC_AGAINST_ONE
                .withUnits(CustomScenario.StartingUnits.ONE_WORKER);
        assertEquals(everything, LoadGame.customScenario(
                        save(world(Player.forCustomScenario(map, everything)), everything)),
                "a one-worker start lost a setting beside it on the way through the save");
    }

    @Test
    @DisplayName("a map played in another tileset loads back in that tileset")
    void aTilesetOverrideSurvivesTheSave() throws IOException {
        PudMap map = pud();
        CustomScenario winter = CustomScenario.MAP_DEFAULT.withTileset(PudMap.Tileset.WINTER);
        CustomScenario read = LoadGame.customScenario(
                save(world(Player.forCustomScenario(map, winter)), winter));

        assertEquals(winter, read, "the save forgot the tileset the map was played in");
        assertEquals(PudMap.Tileset.WINTER, read.applyTo(map).tileset(),
                "the loaded scenario does not put the forest map back in winter");
    }
}
