package net.chonkbase.chonkcraft.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import net.chonkbase.chonkcraft.engine.sound.SoundServer;
import net.chonkbase.runtime.audio.AudioMixer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Sound Options page on the main menu.
 *
 * <p>The volumes could only be changed inside a running game, so a player who
 * found the menu theme too loud had to start a game to turn it down. The page
 * must move the sound that is playing at once, write the level where the
 * in-game sliders write it, and leave a mute for the next game to honour.
 *
 * <p>Every check starts from the main menu and presses its way in, as a player
 * would. The menu has no art and the sound server has no device: what is
 * checked is what the rows say and what the server is told to play at. The
 * settings file is a temporary one, never the player's own.
 */
class SoundOptionsMenuTest {

    private static final List<Path> MAPS = List.of(Paths.get("Alpha.pud"));

    private record Scene(MenuScreen menu, Settings settings, SoundServer server, Path file) {}

    private static Scene scene(Path directory) {
        Path file = directory.resolve(Settings.FILE_NAME);
        Settings settings = Settings.load(file);
        SoundServer server = new SoundServer(new AudioMixer(), null, null, null);
        SoundOptions.apply(server, settings);
        MenuScreen menu = new MenuScreen(640, 480, map -> null, launch -> { });
        menu.setSize(640, 480);
        menu.offerSoundOptions(new SoundOptions(settings, server));
        menu.showMainMenu(null, MAPS);
        return new Scene(menu, settings, server, file);
    }

    /** The main menu, then its Sound Options row. */
    private static Scene soundPage(Path directory) {
        Scene scene = scene(directory);
        scene.menu().pressForTest(scene.menu().captionsForTest().indexOf("Sound Options"));
        return scene;
    }

    private static void type(MenuScreen menu, char key) {
        KeyEvent event = new KeyEvent(menu, KeyEvent.KEY_PRESSED, 0, 0,
                KeyEvent.getExtendedKeyCodeForChar(key), key);
        for (KeyListener listener : menu.getKeyListeners()) {
            listener.keyPressed(event);
        }
    }

    private static void escape(MenuScreen menu) {
        KeyEvent event = new KeyEvent(menu, KeyEvent.KEY_PRESSED, 0, 0,
                KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED);
        for (KeyListener listener : menu.getKeyListeners()) {
            listener.keyPressed(event);
        }
    }

    @Test
    @DisplayName("the main menu opens a sound options page with both volumes and both switches")
    void theMainMenuOpensTheSoundOptions(@TempDir Path directory) {
        Scene scene = scene(directory);
        List<String> main = scene.menu().captionsForTest();
        assertTrue(main.contains("Sound Options"),
                "the main menu offered no way to the sound controls: " + main);
        assertEquals("Exit Program", main.getLast(),
                "Exit Program must stay the last row of the main menu");

        type(scene.menu(), 'o');

        assertEquals("Sound Options", scene.menu().headingForTest(), "the page's heading");
        assertEquals(List.of("Music Volume: 100%", "Effects Volume: 100%", "Music: On",
                        "Effects: On", "Previous Menu"),
                scene.menu().captionsForTest(), "a fresh player's sound page");
    }

    @Test
    @DisplayName("a volume row steps up a tenth at a time and goes round from full to nothing")
    void theVolumeRowsStepAndWrap(@TempDir Path directory) {
        Scene scene = soundPage(directory);

        type(scene.menu(), 'm');
        assertEquals("Music Volume: 0%", scene.menu().captionsForTest().get(0),
                "from full the music row goes round to nothing");
        List<String> seen = new ArrayList<>();
        for (int press = 0; press < 3; press++) {
            type(scene.menu(), 'm');
            seen.add(scene.menu().captionsForTest().get(0));
        }
        assertEquals(List.of("Music Volume: 10%", "Music Volume: 20%", "Music Volume: 30%"),
                seen, "the music row's steps");
        assertEquals(0.3f, scene.server().musicVolume(), 1e-6f,
                "the menu theme was not turned down as the row was pressed");
        assertEquals(1f, scene.server().effectVolume(), 1e-6f,
                "turning the music down moved the effects with it");

        type(scene.menu(), 'e');
        type(scene.menu(), 'e');
        assertEquals("Effects Volume: 10%", scene.menu().captionsForTest().get(1),
                "the effects row's second step from full");
        assertEquals(0.1f, scene.server().effectVolume(), 1e-6f,
                "the menu's effects were not turned down as the row was pressed");
    }

    @Test
    @DisplayName("volumes set in the menu are saved where the in-game sliders save them")
    void theMenuVolumesAreSaved(@TempDir Path directory) {
        Scene scene = soundPage(directory);
        for (int press = 0; press < 5; press++) {
            type(scene.menu(), 'm');
        }
        type(scene.menu(), 'e');

        Settings next = Settings.load(scene.file());
        assertEquals(0.4f, next.musicVolume(), 1e-6f,
                "the music level chosen in the menu was forgotten by the next launch");
        assertEquals(0f, next.effectVolume(), 1e-6f,
                "the effects level chosen in the menu was forgotten by the next launch");
    }

    @Test
    @DisplayName("muting silences the sound but keeps its level, and the next game starts muted")
    void muteSilencesAndKeepsTheLevel(@TempDir Path directory) {
        Scene scene = soundPage(directory);
        for (int press = 0; press < 8; press++) {
            type(scene.menu(), 'm');
        }
        assertEquals(0.7f, scene.server().musicVolume(), 1e-6f, "the fixture's music level");

        type(scene.menu(), 'u');
        assertEquals("Music: Off", scene.menu().captionsForTest().get(2), "the music switch");
        assertEquals("Music Volume: 70%", scene.menu().captionsForTest().get(0),
                "muting lost the level the switch must put back");
        assertEquals(0f, scene.server().musicVolume(), 1e-6f,
                "the menu theme went on playing after the music was switched off");
        assertEquals(1f, scene.server().effectVolume(), 1e-6f,
                "switching the music off silenced the effects too");

        SoundServer nextGame = new SoundServer(new AudioMixer(), null, null, null);
        SoundOptions.apply(nextGame, scene.settings());
        assertEquals(0f, nextGame.musicVolume(), 1e-6f,
                "the next game started with the music the menu had switched off");
        assertEquals(1f, nextGame.effectVolume(), 1e-6f,
                "the next game's effects were silenced by the music switch");

        type(scene.menu(), 'f');
        assertEquals("Effects: Off", scene.menu().captionsForTest().get(3), "the effects switch");
        assertEquals(0f, scene.server().effectVolume(), 1e-6f,
                "the menu went on clicking after the effects were switched off");

        type(scene.menu(), 'u');
        assertEquals("Music: On", scene.menu().captionsForTest().get(2), "the music switch");
        assertEquals(0.7f, scene.server().musicVolume(), 1e-6f,
                "switching the music back on did not put it back where it was");
    }

    @Test
    @DisplayName("a mute lasts the session but is not written to the settings file")
    void aMuteIsNotSaved(@TempDir Path directory) {
        Scene scene = soundPage(directory);
        type(scene.menu(), 'm');
        type(scene.menu(), 'u');

        Settings next = Settings.load(scene.file());
        assertFalse(next.musicMuted(),
                "a mute outlived the program, which is the silent game with nothing on the"
                        + " slider to explain it that the in-game switch has always avoided");
    }

    @Test
    @DisplayName("previous menu and escape both go back to the main menu")
    void previousMenuReturns(@TempDir Path directory) {
        Scene scene = soundPage(directory);
        scene.menu().pressForTest(scene.menu().captionsForTest().indexOf("Previous Menu"));
        assertTrue(scene.menu().captionsForTest().contains("Sound Options"),
                "Previous Menu did not lead back to the main menu");

        type(scene.menu(), 'o');
        escape(scene.menu());
        assertTrue(scene.menu().captionsForTest().contains("Exit Program"),
                "Escape did not lead back to the main menu");
    }
}
