/*
 * TNT Run - A fast-paced parkour minigame for Minecraft.
 * Copyright (C) 2026  Berke Akçen
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package dev.despical.tntrun.sign;

import dev.despical.commons.configuration.ConfigUtils;
import dev.despical.commons.serializer.LocationSerializer;
import dev.despical.tntrun.TNTRun;
import dev.despical.tntrun.arena.Arena;
import dev.despical.tntrun.arena.ArenaRegistry;
import dev.despical.tntrun.arena.options.ArenaKeys;
import dev.despical.tntrun.chat.ChatManager;
import dev.despical.tntrun.game.Game;
import dev.despical.tntrun.game.GameState;
import dev.despical.tntrun.utils.Utils;
import dev.despical.tntrun.utils.Var;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.HandlerList;

import java.util.*;

/**
 * @author Despical
 * <p>
 * Created at 12.12.2025
 */
public class SignManager {

    private String fullGameState;
    private FileConfiguration config;
    private ArenaSignEvents arenaSignEvents;
    private List<String> signLines;

    private final TNTRun plugin;
    private final ChatManager chatManager;
    private final Map<BlockKey, ArenaSign> signsByBlock;
    private final Map<Arena, Set<ArenaSign>> signsByArena;
    private final Map<GameState, String> gameStateToString;
    private final Map<Arena, List<String>> unavailableSigns = new HashMap<>();

    public SignManager(TNTRun plugin) {
        this.plugin = plugin;
        this.chatManager = plugin.getChatManager();
        this.signsByBlock = new HashMap<>();
        this.signsByArena = new HashMap<>();
        this.signLines = List.of();
        this.gameStateToString = new EnumMap<>(GameState.class);
        this.loadSigns();
    }

    private void loadSigns() {
        this.loadConfig();

        ArenaRegistry arenaRegistry = plugin.getArenaRegistry();
        FileConfiguration config = arenaRegistry.getConfig();

        for (Arena arena : arenaRegistry.getArenas()) {
            for (String value : config.getStringList(arena.getId() + ".signs")) {
                Block block;

                try {
                    Location location = LocationSerializer.fromString(value);
                    if (location == null || !location.isWorldLoaded()) {
                        throw new IllegalArgumentException("The sign world is unavailable.");
                    }

                    block = location.getBlock();
                } catch (RuntimeException exception) {
                    unavailableSigns.computeIfAbsent(arena, _ -> new ArrayList<>()).add(value);
                    plugin.getLogger().warning("Keeping an unavailable sign in '%s'. Check its world and location. %s"
                        .formatted(arena.getId(), exception.getMessage()));
                    continue;
                }

                if (block.getState() instanceof Sign) {
                    addArenaSign(arena, block);
                }
            }
        }
    }

    public void reload() {
        this.loadConfig();
        List.copyOf(signsByArena.keySet()).forEach(this::updateSigns);
    }

    public void sendMessage(CommandSender recipient, String path, Var... vars) {
        recipient.sendMessage(getMessageComponent(path, vars));
    }

    public void updateSigns(Arena arena) {
        getSigns(arena).forEach(this::updateSign);
    }

    private void updateSign(ArenaSign arenaSign) {
        Sign sign = arenaSign.sign();

        if (sign == null) {
            removeArenaSign(arenaSign);
            return;
        }

        Arena arena = arenaSign.arena();
        Game game = arena.getGame();

        int onlineCount = game == null ? 0 : game.getUsers().size();
        int maxPlayers = arena.getOption(ArenaKeys.MAX_PLAYERS);

        String state = game == null
            ? gameStateToString.get(GameState.INACTIVE)
            : onlineCount >= maxPlayers ? fullGameState : gameStateToString.get(game.getState());

        SignSide side = sign.getSide(Side.FRONT);
        boolean changed = false;

        for (int i = 0; i < 4; i++) {
            Component line = i < signLines.size()
                ? formatSign(signLines.get(i), state, onlineCount, arena)
                : Component.empty();

            if (Objects.equals(side.line(i), line)) {
                continue;
            }

            side.line(i, line);
            changed = true;
        }

        if (!sign.isWaxed()) {
            sign.setWaxed(true);
            changed = true;
        }

        if (changed) {
            sign.update();
        }
    }

    public void addArenaSign(Arena arena, Block block) {
        ArenaSign arenaSign = new ArenaSign(arena, block);
        ArenaSign existing = getArenaSignByBlock(block);

        if (existing != null) {
            untrackArenaSign(existing);
        }

        trackArenaSign(arenaSign);
        refreshListenerRegistration();

        updateSign(arenaSign);
    }

    public void removeArenaSign(ArenaSign arenaSign) {
        if (arenaSign == null) {
            return;
        }

        untrackArenaSign(arenaSign);
        refreshListenerRegistration();
    }

    public void removeArenaSigns(Arena arena) {
        unavailableSigns.remove(arena);
        Set<ArenaSign> arenaSigns = signsByArena.remove(arena);
        if (arenaSigns == null || arenaSigns.isEmpty()) {
            refreshListenerRegistration();
            return;
        }

        for (ArenaSign arenaSign : arenaSigns) {
            signsByBlock.remove(BlockKey.of(arenaSign.block()));
        }

        refreshListenerRegistration();
    }

    public List<ArenaSign> getSigns(Arena arena) {
        Set<ArenaSign> arenaSigns = signsByArena.get(arena);
        return arenaSigns == null ? List.of() : List.copyOf(arenaSigns);
    }

    public Var[] getSignVars(Block block) {
        Location location = block.getLocation();

        return new Var[]{
            Var.of("%x%", location.getBlockX()),
            Var.of("%y%", location.getBlockY()),
            Var.of("%z%", location.getBlockZ()),
            Var.of("%direction%", directionOf(block.getBlockData()))
        };
    }

    static BlockFace directionOf(BlockData data) {
        return switch (data) {
            case Directional wallSign -> wallSign.getFacing();
            case Rotatable sign -> sign.getRotation();
            default -> BlockFace.SELF;
        };
    }

    /**
     * Retains signs in temporarily unavailable worlds until they can be loaded.
     *
     * @param arena the arena being saved
     * @return the serialized sign locations for this arena
     */
    public List<String> getSignLocations(Arena arena) {
        List<String> locations = new ArrayList<>(unavailableSigns.getOrDefault(arena, List.of()));
        for (ArenaSign entry : getSigns(arena)) {
            if (entry.sign() != null) {
                locations.add(LocationSerializer.toString(entry.block().getLocation()));
            }
        }

        return locations;
    }

    public boolean isGameSign(Block block) {
        return getArenaSignByBlock(block) != null;
    }

    private Component formatSign(String line, String state, int onlineCount, Arena arena) {
        Var[] vars = {
            Var.of("%state%", state),
            Var.of("%players%", onlineCount),
            Var.of("%min_players%", arena.getOption(ArenaKeys.MIN_PLAYERS)),
            Var.of("%max_players%", arena.getOption(ArenaKeys.MAX_PLAYERS)),
            Var.of("%map_name%", arena.getOption(ArenaKeys.MAP_NAME)),
            Var.of("%map_author%", arena.getOption(ArenaKeys.MAP_AUTHOR)),
            Var.of("%map_difficulty%", arena.getOption(ArenaKeys.MAP_DIFFICULTY))
        };

        return chatManager.parseMessage(Utils.format(line, vars));
    }

    ArenaSign getArenaSignByBlock(Block block) {
        BlockKey blockKey = BlockKey.of(block);
        if (blockKey == null) {
            return null;
        }

        ArenaSign arenaSign = signsByBlock.get(blockKey);
        if (arenaSign == null) {
            return null;
        }

        if (block.getState() instanceof Sign) {
            return arenaSign;
        }

        untrackArenaSign(arenaSign);
        refreshListenerRegistration();
        return null;
    }

    private void trackArenaSign(ArenaSign arenaSign) {
        signsByBlock.put(BlockKey.of(arenaSign.block()), arenaSign);
        signsByArena.computeIfAbsent(arenaSign.arena(), _ -> new HashSet<>()).add(arenaSign);
    }

    private void untrackArenaSign(ArenaSign arenaSign) {
        signsByBlock.remove(BlockKey.of(arenaSign.block()));

        Set<ArenaSign> arenaSigns = signsByArena.get(arenaSign.arena());
        if (arenaSigns == null) {
            return;
        }

        arenaSigns.remove(arenaSign);

        if (arenaSigns.isEmpty()) {
            signsByArena.remove(arenaSign.arena());
        }
    }

    private void refreshListenerRegistration() {
        if (signsByBlock.isEmpty()) {
            unregisterArenaSignEvents();
            return;
        }

        registerArenaSignEvents();
    }

    private void registerArenaSignEvents() {
        if (arenaSignEvents != null) {
            return;
        }

        arenaSignEvents = new ArenaSignEvents(this);
    }

    private void unregisterArenaSignEvents() {
        if (arenaSignEvents == null) {
            return;
        }

        HandlerList.unregisterAll(arenaSignEvents);
        arenaSignEvents = null;
    }

    private void loadConfig() {
        config = ConfigUtils.getConfig(plugin, "signs");
        signLines = config.getStringList("lines");

        for (GameState state : GameState.values()) {
            gameStateToString.put(state, getRawString("game-states." + state.getPath()));
        }

        fullGameState = getRawString("game-states.full-game");
    }

    private Component getMessageComponent(String path, Var... vars) {
        return chatManager.parseMessage(getRawString(path), vars);
    }

    private String getRawString(String path) {
        return config.getString(path, "");
    }

    private record BlockKey(UUID worldId, int x, int y, int z) {

        private static BlockKey of(Block block) {
            if (block == null) {
                return null;
            }

            return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }
    }
}
