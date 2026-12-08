package net.chonkbase.chonkcraft.engine;

import java.util.Objects;
import java.util.OptionalInt;
import net.chonkbase.chonkcraft.data.map.PudMap;

/**
 * What the player chose on the single-player Custom Scenario page.
 *
 * <p>Every field has a map-default value, and a scenario that is map-default
 * throughout is the skirmish the map list has always started: the player
 * table {@link Player#forSoloGame} builds, with nothing changed. That is the
 * invariant the page rests on -- a player who opens it and presses Start
 * without touching anything must get exactly the game a click on the map name
 * used to give them.
 *
 * <p>The settings travel as a value, out of the menu with the launch and into
 * the save with the game, rather than as state somewhere for the next game to
 * inherit. A loaded save rebuilds the same player table from them; without
 * that a slot the scenario had closed came back as whatever the map declared.
 *
 * @param race      the local player's race, or null for the map's own
 * @param opponents how many computer opponents, or empty for the map's own
 *                  arrangement
 * @param resources what every active player starts with
 */
public record CustomScenario(PudMap.Race race, OptionalInt opponents,
        StartingResources resources) {

    /** The skirmish the map list started before this page existed. */
    public static final CustomScenario MAP_DEFAULT =
            new CustomScenario(null, OptionalInt.empty(), StartingResources.MAP_DEFAULT);

    public CustomScenario {
        Objects.requireNonNull(opponents, "opponents");
        Objects.requireNonNull(resources, "resources");
        if (race == PudMap.Race.NEUTRAL) {
            throw new IllegalArgumentException("the local player cannot be neutral");
        }
        if (opponents.isPresent() && opponents.getAsInt() < 1) {
            throw new IllegalArgumentException(
                    "a custom scenario has at least one opponent: " + opponents.getAsInt());
        }
    }

    /** Whether every setting is the map's own. */
    public boolean isMapDefault() {
        return race == null && opponents.isEmpty()
                && resources == StartingResources.MAP_DEFAULT;
    }

    public CustomScenario withRace(PudMap.Race chosen) {
        return new CustomScenario(chosen, opponents, resources);
    }

    public CustomScenario withOpponents(OptionalInt chosen) {
        return new CustomScenario(race, chosen, resources);
    }

    public CustomScenario withResources(StartingResources chosen) {
        return new CustomScenario(race, opponents, chosen);
    }

    /**
     * The starting bank a scenario hands every active player.
     *
     * <p>Low, Medium and High are the table retail BNE fills from its lobby
     * resource choice in native {@code 0x004338d0}: 2,100 gold, 1,100 lumber
     * and 1,000 oil; 5,000, 2,000 and 2,000; 10,000, 5,000 and 5,000. That
     * function was read for networked games. Whether the retail single-player
     * Custom Scenario screen fills its banks through the same function has
     * not been read from the binary, so for this page the values are the
     * verified network table applied on the assumption that the solo screen
     * shares it.
     *
     * <p>Map Default keeps the PUD's own figures and, unlike a network game,
     * applies no floor: the floor is the network arm of the same function.
     */
    public enum StartingResources {
        MAP_DEFAULT(-1, -1, -1),
        LOW(2100, 1100, 1000),
        MEDIUM(5000, 2000, 2000),
        HIGH(10000, 5000, 5000);

        private final int gold;
        private final int lumber;
        private final int oil;

        StartingResources(int gold, int lumber, int oil) {
            this.gold = gold;
            this.lumber = lumber;
            this.oil = oil;
        }

        /** The gold every active player starts with; meaningless for map default. */
        public int gold() {
            return gold;
        }

        public int lumber() {
            return lumber;
        }

        public int oil() {
            return oil;
        }
    }
}
