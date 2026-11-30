package com.paralives.engine.world;

import com.paralives.engine.network.PlayerInput;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Authoritative state of the two-dimension tile-grid prototype: a tile map and objects per dimension,
 * both players' positions, and the dimension each is in. Created with a fixed demo layout. This
 * belongs to the earlier tile-grid prototype, which the current game does not use.
 */
public class GameWorld {
    /** Player radius in pixels; positions are kept this far inside the panel. */
    public static final int PLAYER_RADIUS = 18;
    /** Pixels a player moves per tick in each held direction. */
    public static final int PLAYER_SPEED = 4;

    private int playerAX = 260;
    private int playerAY = 230;
    private int playerBX = 820;
    private int playerBY = 230;
    private long tick;
    private DimensionId activeDimension = DimensionId.NORMAL;
    private DimensionId playerADimension = DimensionId.NORMAL;
    private DimensionId playerBDimension = DimensionId.NORMAL;
    private final Map<DimensionId, TileMap> dimensionMaps = new EnumMap<>(DimensionId.class);
    private final Map<DimensionId, List<GameObject>> dimensionObjects =
            new EnumMap<>(DimensionId.class);

    /** Creates the world with the built-in maps and objects for both dimensions. */
    public GameWorld() {
        dimensionMaps.put(DimensionId.NORMAL, createNormalMap());
        dimensionMaps.put(DimensionId.POWERED, createPoweredMap());
        dimensionObjects.put(DimensionId.NORMAL, createNormalObjects());
        dimensionObjects.put(DimensionId.POWERED, createPoweredObjects());
    }

    private TileMap createNormalMap() {
        TileMap map = new TileMap(27, 13);
        map.fill(TileType.FLOOR);
        for (int x = 0; x < map.getWidth(); x++) {
            map.setTile(x, 0, TileType.WALL);
            map.setTile(x, map.getHeight() - 1, TileType.WALL);
        }
        for (int y = 0; y < map.getHeight(); y++) {
            map.setTile(0, y, TileType.WALL);
            map.setTile(map.getWidth() - 1, y, TileType.WALL);
        }
        for (int y = 4; y < 9; y++) {
            map.setTile(12, y, TileType.WATER);
        }
        map.setTile(20, 6, TileType.POWERED);
        return map;
    }

    private TileMap createPoweredMap() {
        TileMap map = new TileMap(27, 13);
        map.fill(TileType.POWERED);
        for (int x = 0; x < map.getWidth(); x++) {
            map.setTile(x, 0, TileType.WALL);
            map.setTile(x, map.getHeight() - 1, TileType.WALL);
        }
        for (int y = 0; y < map.getHeight(); y++) {
            map.setTile(0, y, TileType.WALL);
            map.setTile(map.getWidth() - 1, y, TileType.WALL);
        }
        for (int x = 5; x < 22; x++) {
            map.setTile(x, 6, TileType.WALL);
        }
        map.setTile(13, 6, TileType.FLOOR);
        map.setTile(20, 3, TileType.VOID);
        return map;
    }

    private List<GameObject> createNormalObjects() {
        List<GameObject> objects = new ArrayList<>();
        objects.add(new GameObject(GameObjectType.KEY, 5, 5, DimensionId.NORMAL));
        GameObject door = new GameObject(
                GameObjectType.DOOR, 20, 6, DimensionId.NORMAL);
        door.setActive(true);
        objects.add(door);
        objects.add(new GameObject(GameObjectType.BOX, 8, 8, DimensionId.NORMAL));
        return objects;
    }

    private List<GameObject> createPoweredObjects() {
        List<GameObject> objects = new ArrayList<>();
        objects.add(new GameObject(GameObjectType.LEVER, 4, 3, DimensionId.POWERED));
        objects.add(new GameObject(GameObjectType.VALVE, 20, 3, DimensionId.POWERED));
        GameObject door = new GameObject(
                GameObjectType.DOOR, 13, 6, DimensionId.POWERED);
        door.setActive(true);
        objects.add(door);
        objects.add(new GameObject(GameObjectType.BOX, 16, 9, DimensionId.POWERED));
        return objects;
    }

    /**
     * Advances one tick: moves each player by their input (if the destination is free), handles
     * interact presses (which also toggle that player's dimension), and increments the tick.
     * @param width  panel width in pixels, used to size tiles and clamp movement
     * @param height panel height in pixels
     */
    public void update(PlayerInput inputA, PlayerInput inputB, int width, int height) {
        int nextAX = moveX(playerAX, inputA.isLeft(), inputA.isRight(), width);
        int nextAY = moveY(playerAY, inputA.isUp(), inputA.isDown(), height);
        int nextBX = moveX(playerBX, inputB.isLeft(), inputB.isRight(), width);
        int nextBY = moveY(playerBY, inputB.isUp(), inputB.isDown(), height);

        if (canOccupy(nextAX, nextAY, width, height)) {
            playerAX = nextAX;
            playerAY = nextAY;
        }
        if (canOccupy(nextBX, nextBY, width, height)) {
            playerBX = nextBX;
            playerBY = nextBY;
        }
        if (inputA.isInteract()) {
            interactPlayer(playerAX, playerAY, width, height);
            togglePlayerDimension(true);
        }
        if (inputB.isInteract()) {
            interactPlayer(playerBX, playerBY, width, height);
            togglePlayerDimension(false);
        }
        tick++;
    }

    private void interactPlayer(int playerX, int playerY, int panelWidth, int panelHeight) {
        TileMap map = getActiveTileMap();
        int tileWidth = panelWidth / map.getWidth();
        int tileHeight = panelHeight / map.getHeight();
        if (tileWidth <= 0 || tileHeight <= 0) {
            return;
        }

        int playerTileX = playerX / tileWidth;
        int playerTileY = playerY / tileHeight;
        for (GameObject object : getObjectsForActiveDimension()) {
            int distance = Math.abs(object.getTileX() - playerTileX)
                    + Math.abs(object.getTileY() - playerTileY);
            if (distance > 1) {
                continue;
            }

            switch (object.getType()) {
                case KEY -> object.setCollected(true);
                case LEVER, VALVE -> object.setActive(!object.isActive());
                case DOOR -> {
                    if (hasCollectedKey()) {
                        object.setActive(false);
                    }
                }
                case BOX -> {
                }
            }
        }
    }

    private boolean hasCollectedKey() {
        return dimensionObjects.values().stream()
                .flatMap(List::stream)
                .anyMatch(object -> object.getType() == GameObjectType.KEY
                        && object.isCollected());
    }

    private boolean canOccupy(int x, int y, int panelWidth, int panelHeight) {
        TileMap map = getActiveTileMap();
        int tileWidth = panelWidth / map.getWidth();
        int tileHeight = panelHeight / map.getHeight();
        if (tileWidth <= 0 || tileHeight <= 0) {
            return true;
        }
        int tileX = x / tileWidth;
        int tileY = y / tileHeight;
        if (map.isSolid(tileX, tileY)) {
            return false;
        }
        for (GameObject object : getObjectsForActiveDimension()) {
            if (object.getTileX() == tileX
                    && object.getTileY() == tileY
                    && object.isSolid()) {
                if (object.getType() == GameObjectType.DOOR
                        && hasCollectedKey()) {
                    object.setActive(false);
                    continue;
                }
                return false;
            }
        }
        return true;
    }

    private int moveX(int position, boolean left, boolean right, int width) {
        int next = position;
        if (left) {
            next -= PLAYER_SPEED;
        }
        if (right) {
            next += PLAYER_SPEED;
        }
        return clamp(next, width);
    }

    private int moveY(int position, boolean up, boolean down, int height) {
        int next = position;
        if (up) {
            next -= PLAYER_SPEED;
        }
        if (down) {
            next += PLAYER_SPEED;
        }
        return clamp(next, height);
    }

    private int clamp(int position, int dimension) {
        return Math.max(PLAYER_RADIUS, Math.min(dimension - PLAYER_RADIUS, position));
    }

    /** Captures the current state as a snapshot, with copies of all objects. */
    public GameSnapshot toSnapshot() {
        GameSnapshot snapshot = new GameSnapshot(
                playerAX, playerAY, playerBX, playerBY, tick,
                activeDimension);
        snapshot.setPlayerDimensions(playerADimension, playerBDimension);
        snapshot.setObjects(copyObjects());
        return snapshot;
    }

    private List<GameObject> copyObjects() {
        List<GameObject> copy = new ArrayList<>();
        for (List<GameObject> dimensionObjects : dimensionObjects.values()) {
            for (GameObject object : dimensionObjects) {
                GameObject copied = new GameObject(
                        object.getType(),
                        object.getTileX(),
                        object.getTileY(),
                        object.getDimensionId());
                copied.setActive(object.isActive());
                copied.setCollected(object.isCollected());
                copy.add(copied);
            }
        }
        return copy;
    }

    /**
     * Overwrites positions, tick and dimensions from {@code snapshot} and copies object states onto
     * the matching local objects.
     */
    public void applySnapshot(GameSnapshot snapshot) {
        playerAX = snapshot.getPlayerAX();
        playerAY = snapshot.getPlayerAY();
        playerBX = snapshot.getPlayerBX();
        playerBY = snapshot.getPlayerBY();
        tick = snapshot.getTick();
        activeDimension = snapshot.getActiveDimension();
        setPlayerDimensions(
                snapshot.getPlayerADimension(),
                snapshot.getPlayerBDimension());
        applyObjectState(snapshot.getObjects());
    }

    private void applyObjectState(List<GameObject> snapshotObjects) {
        for (GameObject snapshotObject : snapshotObjects) {
            for (GameObject object : dimensionObjects
                    .getOrDefault(snapshotObject.getDimensionId(), List.of())) {
                if (object.getType() == snapshotObject.getType()
                        && object.getTileX() == snapshotObject.getTileX()
                        && object.getTileY() == snapshotObject.getTileY()) {
                    object.setActive(snapshotObject.isActive());
                    object.setCollected(snapshotObject.isCollected());
                }
            }
        }
    }

    /** Player A's x position in pixels. */
    public int getPlayerAX() {
        return playerAX;
    }

    /** Player A's y position in pixels. */
    public int getPlayerAY() {
        return playerAY;
    }

    /** Player B's x position in pixels. */
    public int getPlayerBX() {
        return playerBX;
    }

    /** Player B's y position in pixels. */
    public int getPlayerBY() {
        return playerBY;
    }

    /** Number of ticks simulated so far. */
    public long getTick() {
        return tick;
    }

    /** The dimension currently shown. */
    public DimensionId getActiveDimension() {
        return activeDimension;
    }

    /** The tile map of the active dimension. */
    public TileMap getActiveTileMap() {
        return dimensionMaps.get(activeDimension);
    }

    /** The tile map of the given dimension. */
    public TileMap getTileMap(DimensionId dimensionId) {
        return dimensionMaps.get(dimensionId);
    }

    /** Objects in the active dimension (live list). */
    public List<GameObject> getObjectsForActiveDimension() {
        return dimensionObjects.getOrDefault(activeDimension, List.of());
    }

    /** Objects in the given dimension (live list); empty if there are none. */
    public List<GameObject> getObjects(DimensionId dimensionId) {
        return dimensionObjects.getOrDefault(dimensionId, List.of());
    }

    /** Shows the given dimension; unknown dimensions are ignored. */
    public void setActiveDimension(DimensionId dimensionId) {
        if (dimensionMaps.containsKey(dimensionId)) {
            activeDimension = dimensionId;
        }
    }

    /** Flips the shown dimension between normal and powered. */
    public void toggleDimension() {
        activeDimension = activeDimension == DimensionId.NORMAL
                ? DimensionId.POWERED
                : DimensionId.NORMAL;
    }

    /** Flips one player's dimension; when it is Player A, the shown dimension follows. */
    public void togglePlayerDimension(boolean playerA) {
        if (playerA) {
            playerADimension = playerADimension == DimensionId.NORMAL
                    ? DimensionId.POWERED
                    : DimensionId.NORMAL;
            activeDimension = playerADimension;
        } else {
            playerBDimension = playerBDimension == DimensionId.NORMAL
                    ? DimensionId.POWERED
                    : DimensionId.NORMAL;
        }
    }

    /** The dimension Player A is in. */
    public DimensionId getPlayerADimension() {
        return playerADimension;
    }

    /** The dimension Player B is in. */
    public DimensionId getPlayerBDimension() {
        return playerBDimension;
    }

    /** Sets the dimension each player is in. */
    public void setPlayerDimensions(DimensionId playerADimension,
                                    DimensionId playerBDimension) {
        this.playerADimension = playerADimension;
        this.playerBDimension = playerBDimension;
    }
}
