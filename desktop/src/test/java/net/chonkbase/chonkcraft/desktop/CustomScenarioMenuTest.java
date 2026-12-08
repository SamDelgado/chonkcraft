package net.chonkbase.chonkcraft.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import net.chonkbase.chonkcraft.data.map.PudMap;
import net.chonkbase.chonkcraft.engine.CustomScenario;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The Custom Scenario page between the single-player map list and the game.
 *
 * <p>Choosing a map used to start it at once, on the map's own settings, with
 * no way to play the other race, fewer opponents or a richer start. The page
 * sits in that gap, so the two things it must not get wrong are the two ends
 * of it: a player who presses Start without touching anything gets exactly
 * the launch a click on the map name used to send, and Previous Menu goes
 * back to the page of maps they came from rather than the first.
 *
 * <p>Every check here starts from the map list and reaches the page by
 * pressing a map, because that is the path a player takes and the one that
 * changed. The menu is built without its art: what is checked is what the
 * rows say and send, which does not depend on the slab they are drawn on.
 */
class CustomScenarioMenuTest {

    /** Eight maps, so the list runs to a second page. */
    private static final List<Path> MAPS = List.of(
            Paths.get("Alpha.pud"), Paths.get("Bravo.pud"), Paths.get("Charlie.pud"),
            Paths.get("Delta.pud"), Paths.get("Echo.pud"), Paths.get("Foxtrot.pud"),
            Paths.get("Golf.pud"), Paths.get("Hotel.pud"));

    /** A person and three computers: three opponents at most. */
    private static PudMap fourSeats() {
        PudMap.PlayerType[] slots = new PudMap.PlayerType[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(slots, PudMap.PlayerType.NOBODY);
        slots[0] = PudMap.PlayerType.PERSON;
        slots[1] = PudMap.PlayerType.COMPUTER;
        slots[2] = PudMap.PlayerType.PERSON;
        slots[3] = PudMap.PlayerType.COMPUTER;
        slots[15] = PudMap.PlayerType.NEUTRAL;
        PudMap.Race[] races = new PudMap.Race[PudMap.PLAYER_MAX];
        java.util.Arrays.fill(races, PudMap.Race.HUMAN);
        races[15] = PudMap.Race.NEUTRAL;
        int[] nothing = new int[PudMap.PLAYER_MAX];
        return new PudMap("four seats", PudMap.Tileset.FOREST, 8, 8, new int[64],
                slots, races, nothing, nothing, nothing, nothing, null, null, List.of());
    }

    private static MenuScreen menu(Function<Path, PudMap> reader,
            AtomicReference<MenuScreen.Launch> chosen) {
        MenuScreen menu = new MenuScreen(640, 480, reader, chosen::set);
        menu.setSize(640, 480);
        return menu;
    }

    /** The map list, then the first map on it. */
    private static MenuScreen scenarioPage(Function<Path, PudMap> reader,
            AtomicReference<MenuScreen.Launch> chosen) {
        MenuScreen menu = menu(reader, chosen);
        menu.showMapsForTest(null, MAPS);
        menu.pressForTest(0);
        return menu;
    }

    /** The captions of the three setting rows. */
    private static List<String> settings(MenuScreen menu) {
        return menu.captionsForTest().subList(0, 3);
    }

    private static void type(MenuScreen menu, char key) {
        KeyEvent event = new KeyEvent(menu, KeyEvent.KEY_PRESSED, 0, 0,
                KeyEvent.getExtendedKeyCodeForChar(key), key);
        for (KeyListener listener : menu.getKeyListeners()) {
            listener.keyPressed(event);
        }
    }

    @Test
    @DisplayName("choosing a map shows its settings, all on map default, instead of starting it")
    void choosingAMapOpensItsSettings() {
        AtomicReference<MenuScreen.Launch> chosen = new AtomicReference<>();
        MenuScreen menu = scenarioPage(map -> fourSeats(), chosen);

        assertNull(chosen.get(), "the map started before its settings were shown");
        assertEquals("Custom Scenario", menu.headingForTest());
        assertEquals(List.of("Race: Map Default", "Opponents: Map Default",
                        "Resources: Map Default", "Units: Map Default", "Tileset: Map Default",
                        "Start Game", "Previous Menu"),
                menu.captionsForTest(), "the page's rows");
    }

    @Test
    @DisplayName("starting without touching anything is the game a click on the map used to start")
    void startingOnDefaultsIsTheOldLaunch() {
        AtomicReference<MenuScreen.Launch> chosen = new AtomicReference<>();
        MenuScreen menu = scenarioPage(map -> fourSeats(), chosen);

        menu.pressForTest(5);

        assertNotNull(chosen.get(), "Start sent nothing");
        assertEquals(MenuScreen.Launch.skirmish(MAPS.getFirst()), chosen.get(),
                "an untouched scenario launched something other than the map's own game");
        assertEquals(true, chosen.get().scenario().isMapDefault(),
                "an untouched scenario carried a changed setting");
    }

    @Test
    @DisplayName("each setting steps through its values and says the current one")
    void settingsCycleAndCaptionTheirValue() {
        MenuScreen menu = scenarioPage(map -> fourSeats(), new AtomicReference<>());

        menu.pressForTest(0);
        assertEquals("Race: Human", settings(menu).get(0));
        menu.pressForTest(0);
        assertEquals("Race: Orc", settings(menu).get(0));
        menu.pressForTest(0);
        assertEquals("Race: Map Default", settings(menu).get(0),
                "the race does not come back round to the map's own");

        List<String> opponents = new ArrayList<>();
        for (int press = 0; press < 4; press++) {
            menu.pressForTest(1);
            opponents.add(settings(menu).get(1));
        }
        assertEquals(List.of("Opponents: 1", "Opponents: 2", "Opponents: 3",
                        "Opponents: Map Default"), opponents,
                "a map with four playable slots offers one to three opponents");

        List<String> resources = new ArrayList<>();
        for (int press = 0; press < 4; press++) {
            menu.pressForTest(2);
            resources.add(settings(menu).get(2));
        }
        assertEquals(List.of("Resources: Low", "Resources: Medium", "Resources: High",
                "Resources: Map Default"), resources);
    }

    @Test
    @DisplayName("start launches the chosen map with every setting the page shows")
    void startCarriesTheChosenSettings() {
        AtomicReference<MenuScreen.Launch> chosen = new AtomicReference<>();
        MenuScreen menu = scenarioPage(map -> fourSeats(), chosen);

        menu.pressForTest(0);
        menu.pressForTest(0);
        menu.pressForTest(1);
        menu.pressForTest(1);
        for (int press = 0; press < 3; press++) {
            menu.pressForTest(2);
        }
        menu.pressForTest(3);
        menu.pressForTest(4);
        menu.pressForTest(4);
        assertNull(chosen.get(), "changing a setting started the game");
        menu.pressForTest(5);

        assertNotNull(chosen.get(), "Start sent nothing");
        assertEquals(MAPS.getFirst(), chosen.get().map(), "the wrong map was started");
        assertEquals(new CustomScenario(PudMap.Race.ORC, OptionalInt.of(2),
                        CustomScenario.StartingResources.HIGH,
                        CustomScenario.StartingUnits.ONE_WORKER, PudMap.Tileset.WINTER),
                chosen.get().scenario(),
                "the launch lost a setting the page showed");
    }

    @Test
    @DisplayName("the units row offers one worker, named for the race the player will have")
    void theUnitsRowNamesTheWorkerOfThePlayersRace() {
        MenuScreen menu = scenarioPage(map -> fourSeats(), new AtomicReference<>());

        type(menu, 'u');
        assertEquals("Units: One Peasant Only", menu.captionsForTest().get(3),
                "a human player on one worker is offered a peasant");
        type(menu, 'r');
        type(menu, 'r');
        assertEquals("Units: One Peon Only", menu.captionsForTest().get(3),
                "an orc player was still promised a peasant");
        type(menu, 'u');
        assertEquals("Units: Map Default", menu.captionsForTest().get(3),
                "the units row does not come back round to the map's own");
    }

    @Test
    @DisplayName("the tileset row steps through the four terrains and back to the map's own")
    void theTilesetRowCyclesTheFourTerrains() {
        MenuScreen menu = scenarioPage(map -> fourSeats(), new AtomicReference<>());

        List<String> seen = new ArrayList<>();
        for (int press = 0; press < 5; press++) {
            type(menu, 't');
            seen.add(menu.captionsForTest().get(4));
        }
        assertEquals(List.of("Tileset: Forest", "Tileset: Winter", "Tileset: Wasteland",
                        "Tileset: Swamp", "Tileset: Map Default"), seen,
                "the tileset row's values");
    }

    @Test
    @DisplayName("the hotkeys step the settings and start the game")
    void hotkeysReachEveryRow() {
        AtomicReference<MenuScreen.Launch> chosen = new AtomicReference<>();
        MenuScreen menu = scenarioPage(map -> fourSeats(), chosen);

        type(menu, 'r');
        type(menu, 'o');
        type(menu, 'e');
        assertEquals(List.of("Race: Human", "Opponents: 1", "Resources: Low"), settings(menu),
                "a hotkey did not step its row");
        type(menu, 's');

        assertNotNull(chosen.get(), "the Start hotkey sent nothing");
        assertEquals(new CustomScenario(PudMap.Race.HUMAN, OptionalInt.of(1),
                CustomScenario.StartingResources.LOW), chosen.get().scenario());
    }

    @Test
    @DisplayName("previous menu goes back to the page of maps the player came from")
    void previousMenuReturnsToTheSamePageOfMaps() {
        AtomicReference<MenuScreen.Launch> chosen = new AtomicReference<>();
        MenuScreen menu = menu(map -> fourSeats(), chosen);
        menu.showMapsForTest(null, MAPS);
        menu.pressForTest(6);
        assertEquals("Maps 7 to 8 of 8", menu.headingForTest(),
                "the fixture must reach the second page or it proves nothing");
        menu.pressForTest(1);
        assertEquals("Custom Scenario", menu.headingForTest());

        assertEquals("Previous Menu", menu.captionsForTest().get(6));
        menu.pressForTest(6);

        assertEquals("Maps 7 to 8 of 8", menu.headingForTest(),
                "Previous Menu went somewhere other than the page the map was chosen from");
        assertEquals("Hotel", menu.captionsForTest().get(1));
        assertNull(chosen.get(), "going back started a game");
    }

    @Test
    @DisplayName("a map that cannot be read still starts, on its own settings only")
    void anUnreadableMapOffersOnlyItsDefaults() {
        AtomicReference<MenuScreen.Launch> chosen = new AtomicReference<>();
        MenuScreen menu = scenarioPage(map -> null, chosen);

        menu.pressForTest(0);
        menu.pressForTest(1);
        assertEquals("Race: Map Default", settings(menu).get(0),
                "a race was offered for a map whose player slot is unknown");
        assertEquals("Opponents: Map Default", settings(menu).get(1),
                "an opponent count was offered for a map whose slots are unknown");
        menu.pressForTest(5);

        assertEquals(MenuScreen.Launch.skirmish(MAPS.getFirst()), chosen.get(),
                "the unreadable map did not launch as the map list would have");
    }
}
