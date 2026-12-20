package com.date44.dMChat;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sends per-viewer virtual player-list entries through PacketEvents. Real
 * player entries are hidden for each viewer and replaced with formatted cells
 * arranged in columns like a custom tab list.
 */
final class VirtualTabList {
    private static final long FAKE_UUID_NAMESPACE = 0x444D434841540000L;
    private static final int FAKE_PING = 0;
    private static final EnumSet<WrapperPlayServerPlayerInfoUpdate.Action> ADD_ACTIONS =
            EnumSet.of(
                    WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_GAME_MODE,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LATENCY,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_DISPLAY_NAME,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LIST_ORDER,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_HAT);
    private static final EnumSet<WrapperPlayServerPlayerInfoUpdate.Action> UPDATE_ACTIONS =
            EnumSet.of(
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_GAME_MODE,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LATENCY,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_DISPLAY_NAME,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LIST_ORDER,
                    WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_HAT);

    private final Map<UUID, ViewerState> viewerStates = new HashMap<>();

    void send(Player viewer, List<Component> cells) {
        if (!viewer.isOnline()) {
            return;
        }

        ViewerState state = viewerStates.computeIfAbsent(viewer.getUniqueId(), id -> new ViewerState());
        List<UUID> toHide = new ArrayList<>();
        Set<UUID> onlineIds = new HashSet<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            UUID onlineId = online.getUniqueId();
            onlineIds.add(onlineId);
            if (!state.hiddenReal.contains(onlineId)) {
                toHide.add(onlineId);
            }
        }
        state.hiddenReal.retainAll(onlineIds);
        if (!toHide.isEmpty()) {
            sendPacket(viewer, new WrapperPlayServerPlayerInfoRemove(toHide));
            state.hiddenReal.addAll(toHide);
        }

        int count = cells.size();
        if (state.fakeCount != count) {
            if (state.fakeCount > 0) {
                sendFakeRemove(viewer, state.fakeCount);
            }
            state.fakeCount = count;
            if (count > 0) {
                sendFakeEntries(viewer, cells, true);
            }
            return;
        }
        if (count > 0) {
            sendFakeEntries(viewer, cells, false);
        }
    }

    void forget(UUID viewerId) {
        viewerStates.remove(viewerId);
    }

    void restoreAll() {
        for (Player viewer : List.copyOf(Bukkit.getOnlinePlayers())) {
            restore(viewer);
        }
        viewerStates.clear();
    }

    private void restore(Player viewer) {
        ViewerState state = viewerStates.remove(viewer.getUniqueId());
        if (state == null || !viewer.isOnline()) {
            return;
        }
        if (state.fakeCount > 0) {
            sendFakeRemove(viewer, state.fakeCount);
        }
        if (!state.hiddenReal.isEmpty()) {
            sendRealEntries(viewer, state.hiddenReal);
        }
    }

    private void sendFakeRemove(Player viewer, int count) {
        List<UUID> ids = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            ids.add(fakeId(index));
        }
        sendPacket(viewer, new WrapperPlayServerPlayerInfoRemove(ids));
    }

    private void sendFakeEntries(Player viewer, List<Component> cells, boolean full) {
        int total = cells.size();
        List<WrapperPlayServerPlayerInfoUpdate.PlayerInfo> entries = new ArrayList<>(total);
        for (int index = 0; index < total; index++) {
            Component displayName = cells.get(index);
            if (displayName == null) {
                displayName = Component.empty();
            }
            UserProfile profile = new UserProfile(fakeId(index), fakeName(index));
            // The client sorts player-list entries by list order descending.
            int listOrder = total - index;
            entries.add(new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                    profile,
                    true,
                    FAKE_PING,
                    GameMode.SURVIVAL,
                    displayName,
                    null,
                    listOrder,
                    false));
        }
        EnumSet<WrapperPlayServerPlayerInfoUpdate.Action> actions = full
                ? EnumSet.copyOf(ADD_ACTIONS)
                : EnumSet.copyOf(UPDATE_ACTIONS);
        sendPacket(viewer, new WrapperPlayServerPlayerInfoUpdate(actions, entries));
    }

    private void sendRealEntries(Player viewer, Set<UUID> playerIds) {
        List<WrapperPlayServerPlayerInfoUpdate.PlayerInfo> entries = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!playerIds.contains(online.getUniqueId())) {
                continue;
            }
            UserProfile profile = realProfile(online);
            int ping = PacketEvents.getAPI().getPlayerManager().getPing(online);
            GameMode gameMode = toPacketGameMode(online.getGameMode());
            entries.add(new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                    profile,
                    true,
                    ping,
                    gameMode,
                    null,
                    null,
                    online.getPlayerListOrder(),
                    true));
        }
        if (!entries.isEmpty()) {
            sendPacket(viewer, new WrapperPlayServerPlayerInfoUpdate(
                    EnumSet.copyOf(ADD_ACTIONS), entries));
        }
    }

    private static UserProfile realProfile(Player player) {
        PlayerProfile paperProfile = player.getPlayerProfile();
        List<TextureProperty> textures = new ArrayList<>();
        for (ProfileProperty property : paperProfile.getProperties()) {
            textures.add(new TextureProperty(
                    property.getName(),
                    property.getValue(),
                    property.getSignature()));
        }
        return new UserProfile(player.getUniqueId(), player.getName(), textures);
    }

    private static GameMode toPacketGameMode(org.bukkit.GameMode gameMode) {
        return switch (gameMode) {
            case CREATIVE -> GameMode.CREATIVE;
            case ADVENTURE -> GameMode.ADVENTURE;
            case SPECTATOR -> GameMode.SPECTATOR;
            default -> GameMode.SURVIVAL;
        };
    }

    private static void sendPacket(Player viewer, PacketWrapper<?> packet) {
        if (!viewer.isOnline()) {
            return;
        }
        PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
    }

    private static UUID fakeId(int index) {
        return new UUID(FAKE_UUID_NAMESPACE, index);
    }

    private static String fakeName(int index) {
        return "dmchat_" + index;
    }

    private static final class ViewerState {
        private final Set<UUID> hiddenReal = new HashSet<>();
        private int fakeCount;
    }
}
