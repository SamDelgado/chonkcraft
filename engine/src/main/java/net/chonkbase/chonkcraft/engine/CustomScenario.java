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
 * @param units     what every active player starts with on the map
 * @param tileset   the terrain the map is drawn in, or null for the map's own
 */
public record CustomScenario(PudMap.Race race, OptionalInt opponents,
        StartingResources resources, StartingUnits units, PudMap.Tileset tileset) {

    /** The skirmish the map list started before this page existed. */
    public static final CustomScenario MAP_DEFAULT = new CustomScenario(null,
            OptionalInt.empty(), StartingResources.MAP_DEFAULT, StartingUnits.MAP_DEFAULT,
            null);

    /** A scenario that keeps the map's own units and tileset. */
    public CustomScenario(PudMap.Race race, OptionalInt opponents, StartingResources resources) {
        this(race, opponents, resources, StartingUnits.MAP_DEFAULT, null);
    }

    /** A scenario that keeps the map's own tileset. */
    public CustomScenario(PudMap.Race race, OptionalInt opponents, StartingResources resources,
            StartingUnits units) {
        this(race, opponents, resources, units, null);
    }

    public CustomScenario {
        Objects.requireNonNull(opponents, "opponents");
        Objects.requireNonNull(resources, "resources");
        Objects.requireNonNull(units, "units");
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
                && resources == StartingResources.MAP_DEFAULT
                && units == StartingUnits.MAP_DEFAULT
                && tileset == null;
    }

    public CustomScenario withRace(PudMap.Race chosen) {
        return new CustomScenario(chosen, opponents, resources, units, tileset);
    }

    public CustomScenario withOpponents(OptionalInt chosen) {
        return new CustomScenario(race, chosen, resources, units, tileset);
    }

    public CustomScenario withResources(StartingResources chosen) {
        return new CustomScenario(race, opponents, chosen, units, tileset);
    }

    public CustomScenario withUnits(StartingUnits chosen) {
        return new CustomScenario(race, opponents, resources, chosen, tileset);
    }

    public CustomScenario withTileset(PudMap.Tileset chosen) {
        return new CustomScenario(race, opponents, resources, units, chosen);
    }

    /**
     * The map as this scenario plays it: the same map, drawn in the chosen
     * tileset.
     *
     * <p>Applied once, to the map as it is read and before anything is built
     * from it, because everything that depends on the terrain -- the tile
     * table the ground's passability comes from, the ground art and its
     * palette cycling, the minimap, the buildings' and oil patches' sprites,
     * the command buttons' icons -- asks the map which tileset it is in.
     * Swapping it any later leaves some of those answering for the old one.
     * A loaded save applies it again, from the scenario the save carries, so
     * the terrain changes the save records land on the same table.
     *
     * <p>A Warcraft II map stores terrain as tileset-independent codes, and
     * the four native tile tables agree on what every code they share means:
     * the same passability flags and the same terrain role, with only the
     * picture differing. They disagree on twelve codes, all of them extra
     * picture variants of solid water and solid coast -- winter and wasteland
     * draw eight water variants where forest and swamp draw four, and swamp
     * draws ten coast variants where the others draw twelve. A map using one
     * of those under a tileset that lacks it would load the square as an
     * undefined tile, with no flags and nothing to draw; each is instead
     * given one of the target tileset's own variants of the same solid
     * terrain, chosen by its variant number, which carries the same flags.
     * That substitution, and offering the override at all, is this fork's
     * own choice; retail's handling of a tileset override has not been read
     * from the binary.
     *
     * @return the map unchanged when the scenario keeps the map's tileset or
     *     names the one it already has
     */
    public PudMap applyTo(PudMap source) {
        if (tileset == null || tileset == source.tileset()) {
            return source;
        }
        net.chonkbase.chonkcraft.engine.map.Tileset target =
                net.chonkbase.chonkcraft.engine.map.TilesetCatalog.create(tileset).tileset();
        int[] tiles = source.tiles().clone();
        for (int i = 0; i < tiles.length; i++) {
            tiles[i] = retile(tiles[i], target);
        }
        return new PudMap(source.description(), tileset, source.width(), source.height(),
                tiles, source.players(), source.races(), source.startGold(),
                source.startLumber(), source.startOil(), source.aiTypes(), source.unitData(),
                source.upgradeData(), source.units());
    }

    /** A tile code the target tileset defines: the code itself, or a sibling variant. */
    private static int retile(int code, net.chonkbase.chonkcraft.engine.map.Tileset target) {
        if (target.tile(code).isDefined()) {
            return code;
        }
        int group = code & ~0xF;
        int[] variants = new int[16];
        int count = 0;
        for (int variant = group; variant < group + 16; variant++) {
            if (target.tile(variant).isDefined()) {
                variants[count++] = variant;
            }
        }
        return count == 0 ? code : variants[(code & 0xF) % count];
    }

    /**
     * What every active player finds on the map when the game starts.
     *
     * <p>{@link #MAP_DEFAULT} is whatever the map places. {@link #ONE_WORKER}
     * places, for each active slot -- the player and every computer -- none of
     * that slot's own units or buildings and a single worker of the slot's
     * race instead, a peasant for human and a peon for orc, at the slot's
     * start location. Gold mines, oil patches, critters and the other
     * ownerless map pieces stay where the map put them, and so does
     * everything owned by a neutral or rescue slot. {@code GameData.populate}
     * is where this is applied.
     *
     * <p>The rule is this fork's own. Retail offers a starting-units choice
     * on its Custom Scenario screen, but how it places the worker -- which
     * square, what it does on a slot with no start location -- has not been
     * read from the binary, so a game started on one worker here may open
     * with the worker a square or two from where retail would put it.
     */
    public enum StartingUnits {
        MAP_DEFAULT,
        ONE_WORKER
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
