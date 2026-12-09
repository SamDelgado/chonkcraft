package net.chonkbase.chonkcraft.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A launcher built with the update channel off plays the game it carries.
 *
 * <p>This fork packages such a launcher for computers that already have the
 * official game: their shared library holds the official versions and
 * {@code launcher.properties} selects the newest of them. Each test starts
 * from that library in a temporary launcher home, installs the bundled game
 * the way a packaged launcher does on start, and asks which game Play runs.
 */
class UpdatesOffPlaysTheBundledGameTest {

    private static final String OFFICIAL = "2026.0916.152";
    private static final String OFFICIAL_BUNDLED = "0.1.1-beta22";
    private static final String FAMILY = "0.1.1-family1";

    @TempDir
    Path temporary;
    private LauncherHome home;
    private GameReleaseManager releases;
    private KeyPair signingKey;

    @BeforeEach
    void anOfficialLibrary() throws Exception {
        signingKey = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        home = new LauncherHome(temporary.resolve("home"));
        releases = new GameReleaseManager(home, Map.of("test-key", signingKey.getPublic()));
        home.create();
        for (String version : List.of(OFFICIAL_BUNDLED, OFFICIAL)) {
            Path directory = home.versions().resolve(version);
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("game.jar"), "official " + version);
        }
        LauncherState state = LauncherState.load(home.stateFile());
        state.selectVersion(OFFICIAL);
        state.save();
    }

    @AfterEach
    void clearSettings() {
        System.clearProperty("chonkcraft.update.check");
        System.clearProperty("chonkcraft.update.catalog");
        System.clearProperty("chonkcraft.bootstrap.game");
        System.clearProperty("chonkcraft.bootstrap.version");
    }

    /** Points the launcher at a bundled game, as a packaged app's directory does. */
    private void bundle(String contents) throws Exception {
        Path game = temporary.resolve("app/bootstrap-game.jar");
        Files.createDirectories(game.getParent());
        Files.writeString(game, contents, StandardCharsets.US_ASCII);
        System.setProperty("chonkcraft.bootstrap.game", game.toString());
        System.setProperty("chonkcraft.bootstrap.version", FAMILY);
    }

    /** What Play runs on a fresh launcher start. */
    private GameReleaseManager.Installed play() throws Exception {
        GameReleaseManager.Installed bundled = Main.installBootstrap(releases);
        return Main.playableGame(releases, LauncherState.load(home.stateFile()), bundled);
    }

    @Test
    @DisplayName("with updates off, play runs the bundled game over the official selection")
    void theBundledGameIsPlayedOverTheOfficialSelection() throws Exception {
        System.setProperty("chonkcraft.update.check", "false");
        bundle("family game");

        GameReleaseManager.Installed played = play();

        assertNotNull(played, "no game was ready to play");
        assertEquals(FAMILY, played.version(),
                "the launcher played the official selection instead of its own game");
        assertEquals("family game", Files.readString(played.gameJar()),
                "the game played is not the bundled one");
        assertEquals(OFFICIAL, LauncherState.load(home.stateFile()).selectedVersion(),
                "the official launcher's selection was rewritten, so it would open this game");
    }

    @Test
    @DisplayName("a rebuild under the same version label plays the new game, not the old copy")
    void aRebuildUnderTheSameLabelIsPlayed() throws Exception {
        System.setProperty("chonkcraft.update.check", "false");
        bundle("first family build");
        assertEquals("first family build", Files.readString(play().gameJar()),
                "the first build was not played");

        bundle("second family build");
        assertEquals("second family build", Files.readString(play().gameJar()),
                "the library kept the first build under the reused label");
    }

    @Test
    @DisplayName("after the official launcher selects a newer official game, play still runs the bundled game")
    void anOfficialSelectionMadeInBetweenIsIgnored() throws Exception {
        System.setProperty("chonkcraft.update.check", "false");
        bundle("family game");
        play();

        // What an official launcher does with a newly published game.
        Path newer = home.versions().resolve("2026.1001.170");
        Files.createDirectories(newer);
        Files.writeString(newer.resolve("game.jar"), "newer official");
        LauncherState official = LauncherState.load(home.stateFile());
        official.stageVersion("2026.1001.170");
        official.save();

        assertEquals(FAMILY, play().version(),
                "the official launcher's later choice took Play away from the bundled game");
        assertEquals("2026.1001.170", LauncherState.load(home.stateFile()).selectedVersion(),
                "the official launcher's pending choice was disturbed");
    }

    @Test
    @DisplayName("with updates off, closing the game neither checks nor installs a published game")
    void gameExitInstallsNothing() throws Exception {
        System.setProperty("chonkcraft.update.check", "false");
        bundle("family game");
        GameReleaseManager.Installed bundled = play();
        System.setProperty("chonkcraft.update.catalog", publishedCatalog().toUri().toString());
        // One more official version, so an ordinary launcher's keep-three
        // pruning would delete the oldest official game.
        Path older = home.versions().resolve("2026.0801.100");
        Files.createDirectories(older);
        Files.writeString(older.resolve("game.jar"), "older official");

        LauncherState state = LauncherState.load(home.stateFile());
        Main.checkForUpdateAfterExit(releases, state);
        Main.pruneLibrary(releases, state);

        assertNull(releases.find("9.9.9"),
                "a published game was downloaded although updates are off");
        assertEquals(FAMILY, Main.playableGame(releases,
                        LauncherState.load(home.stateFile()), bundled).version(),
                "the next Play no longer runs the bundled game");
        assertTrue(Files.isDirectory(home.versions().resolve(OFFICIAL_BUNDLED)),
                "the official launcher's versions were pruned by this launcher");
        assertFalse(Files.exists(home.releaseNotesFile()),
                "the official release history was fetched although updates are off");

        // The history an official launcher leaves in the shared home.
        Files.write(home.releaseNotesFile(), ReleaseNotesCatalog.encode(
                new ReleaseNotesCatalog.History(List.of(new ReleaseNotesCatalog.Entry(
                        OFFICIAL, "2026-09-16T15:20:00Z", "An official release",
                        "- Something the bundled game does not contain.", "official")))));
        assertFalse(releases.cachedReleaseNotes().entries().isEmpty(),
                "the fixture history does not read back");
        assertTrue(Main.startingReleaseNotes(releases).entries().isEmpty(),
                "the launcher offers release notes for games it does not play");
    }

    @Test
    @DisplayName("with updates on, the official selection is still the game played")
    void updatesOnKeepTheSelection() throws Exception {
        bundle("family game");

        assertEquals(OFFICIAL, play().version(),
                "turning nothing off changed which game an ordinary launcher plays");
    }

    /** A signed catalog the launcher would install if it looked. */
    private Path publishedCatalog() throws Exception {
        Path server = temporary.resolve("server");
        Files.createDirectories(server);
        Path game = server.resolve("game.jar");
        Files.writeString(game, "published game");
        Properties values = new Properties();
        values.setProperty("format", "chonkcraft-release-3");
        values.setProperty("version", "9.9.9");
        values.setProperty("game.url", "game.jar");
        values.setProperty("game.sha256", GameReleaseManager.sha256(game));
        values.setProperty("game.bytes", Long.toString(Files.size(game)));
        var payloadText = new java.io.StringWriter();
        values.store(payloadText, "");
        byte[] payload = payloadText.toString().getBytes(StandardCharsets.ISO_8859_1);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(signingKey.getPrivate());
        signer.update(payload);
        Properties envelope = new Properties();
        envelope.setProperty("format", "chonkcraft-signed-release-1");
        envelope.setProperty("key.id", "test-key");
        envelope.setProperty("payload", Base64.getEncoder().encodeToString(payload));
        envelope.setProperty("signature", Base64.getEncoder().encodeToString(signer.sign()));
        Path catalog = server.resolve("latest.properties");
        try (var out = Files.newOutputStream(catalog)) {
            envelope.store(out, "");
        }
        // The catalog is genuinely installable, so the check above is known
        // to be measuring the switch rather than a broken catalog.
        assertEquals("9.9.9", catalogVersion(catalog), "the fixture catalog does not verify");
        return catalog;
    }

    private String catalogVersion(Path catalog) throws Exception {
        String previous = System.getProperty("chonkcraft.update.catalog");
        System.setProperty("chonkcraft.update.catalog", catalog.toUri().toString());
        try {
            return releases.latest().version();
        } finally {
            if (previous == null) {
                System.clearProperty("chonkcraft.update.catalog");
            } else {
                System.setProperty("chonkcraft.update.catalog", previous);
            }
        }
    }
}
