package net.chonkbase.chonkcraft.desktop;

import net.chonkbase.chonkcraft.engine.sound.SoundServer;

/**
 * The two volumes and the two mute switches, as the main menu changes them.
 *
 * <p>The volumes used to be reachable only from inside a running game, so a
 * player who found the menu theme too loud had to start a game to turn it
 * down. This is the menu's handle on the same two things the in-game options
 * page moves: the level goes into {@link Settings} and is written out exactly
 * as the in-game sliders write it, and the sound server that is playing hears
 * of it at once through {@link SoundServer#setMusicVolume} and
 * {@link SoundServer#setEffectVolume}, which is where the in-game sliders end
 * up too.
 *
 * <p>A mute leaves the saved level alone and plays at nothing instead, which
 * is how Ctrl+S and Ctrl+M mute in a game; {@link #apply} is the one place
 * that turns the pair into what a sound server plays at, for the menu, the
 * cutscenes and the start of every game alike.
 */
final class SoundOptions {

    private final Settings settings;

    /** The menu's sound server, or null when there is no device to tell. */
    private final SoundServer server;

    SoundOptions(Settings settings, SoundServer server) {
        this.settings = settings;
        this.server = server;
    }

    /**
     * Sets a sound server to the saved volumes, at nothing where muted.
     *
     * <p>Every device opened outside a running game and every game's own goes
     * through here, so a mute chosen in the menu is honoured by the next game
     * and by the cutscenes before it, not only by the menu theme.
     */
    static void apply(SoundServer server, Settings settings) {
        if (server == null) {
            return;
        }
        server.setEffectVolume(settings.effectsMuted() ? 0f : settings.effectVolume());
        server.setMusicVolume(settings.musicMuted() ? 0f : settings.musicVolume());
    }

    float musicVolume() {
        return settings.musicVolume();
    }

    float effectVolume() {
        return settings.effectVolume();
    }

    boolean musicMuted() {
        return settings.musicMuted();
    }

    boolean effectsMuted() {
        return settings.effectsMuted();
    }

    void setMusicVolume(float volume) {
        settings.setVolumes(settings.effectVolume(), volume);
        changed();
    }

    void setEffectVolume(float volume) {
        settings.setVolumes(volume, settings.musicVolume());
        changed();
    }

    void setMusicMuted(boolean muted) {
        settings.setMuted(settings.effectsMuted(), muted);
        changed();
    }

    void setEffectsMuted(boolean muted) {
        settings.setMuted(muted, settings.musicMuted());
        changed();
    }

    private void changed() {
        settings.save();
        apply(server, settings);
    }
}
