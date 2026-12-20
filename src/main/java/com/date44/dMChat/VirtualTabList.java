package com.date44.dMChat;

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
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Sends per-viewer virtual player-list entries through PacketEvents. Real
 * player entries stay in the client's player info map (so skins and chat keep
 * working) but are marked as unlisted, and transparent virtual entries render
 * the configured cells in columns.
 */
final class VirtualTabList {
    private static final long FAKE_UUID_NAMESPACE = 0x444D434841540000L;
    private static final int FAKE_PING = 0;
    // Signed texture property for a fully transparent skin. Virtual entries use
    // it so the client does not draw default player heads in the tab list.
    private static final String EMPTY_SKIN_VALUE =
            "ewogICJ0aW1lc3RhbXAiIDogMTYyMzE2OTU1ODA0NiwKICAicHJvZmlsZUlkIiA6ICIwYTUzMDU0MTM4YWI0YjIyOTVhMGNlZmJiMGU4MmFkYiIsCiAgInByb2ZpbGVOYW1lIiA6ICJQX0hpc2lybyIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS9hNjdjODk0NTZlYTJmY2Q1OGNkZjU1N2MwMTM1NzYzMmQ0ZjBkMjhjNTFkZDBkOGY3OWE0YzczOTM1MmY3MWE3IiwKICAgICAgIm1ldGFkYXRhIiA6IHsKICAgICAgICAibW9kZWwiIDogInNsaW0iCiAgICAgIH0KICAgIH0KICB9Cn0=";
    private static final String EMPTY_SKIN_SIGNATURE =
            "Om8MdEqpHhY+xV5ZM6GWzRePT/QKmMhKAf7E5HonxhwDSZT1OpbHcef2t/LpkfqSO1pIQo03K2UOtod+HP2i1Iof6i6BK5YsAyJDyZ/SiXjfkehaaS+T+pr4pWBxgVLq4CGEIKM4C6Mo57aLAx786hdSfxFHn+fKRrAKqSBGml58P3eJ0UKXOifwnO6qtZdVmRALkNXIRwm6mHMh10ANf/yoPZDkXSPa3sKcrDUIpX4oPKh86fUhcFUmLQvYQJfZ1r8GPkJY7153kiJWuLQEyyInlmdmFkiuA/Kf2FENmd6L/jWT+AubUuli3qh3iWffuoNbN8mNJtyL7BK/F60ZpDTShU0GV8D3pyR8UPCOGPY3sE83rZITXUvFsIU0VPEx0V+zPOwfXzsdHlMdgXTkc4EotiSEh30DJKhmIp7mw2O2++4wYP4ePXE4Nni71yLHVK8fx13R/obmwwVP1c/KQ1SPDa2/j9cXfdFgepQumPpj9ZyBNEegs6hx3eQ0AePsLwTC78SdBApHlqR0AwvBjGi6NT0XSiakkfQDLYJFPGOtaz8CFLJc+7AmQLrgWPc0gjBysXJlbpNhnBVT4j2ZDgFpcwOqiNhnmcW1DvN/JhwYHD27JUcFz49vyomBr9iJC3LaCLf96WX+5bQFbyjW1hiNBbR/N2Gp4voP9w+WPUc=";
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
            sendRealListed(viewer, toHide, false);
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
        for (ViewerState state : viewerStates.values()) {
            state.hiddenReal.remove(viewerId);
        }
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
            sendRealListed(viewer, state.hiddenReal, true);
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
            profile.getTextureProperties().add(new TextureProperty(
                    "textures",
                    EMPTY_SKIN_VALUE,
                    EMPTY_SKIN_SIGNATURE));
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

    private void sendRealListed(Player viewer, Collection<UUID> playerIds, boolean listed) {
        if (playerIds.isEmpty()) {
            return;
        }
        List<WrapperPlayServerPlayerInfoUpdate.PlayerInfo> entries = new ArrayList<>(playerIds.size());
        for (UUID playerId : playerIds) {
            WrapperPlayServerPlayerInfoUpdate.PlayerInfo entry =
                    new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(playerId);
            entry.setListed(listed);
            entries.add(entry);
        }
        sendPacket(viewer, new WrapperPlayServerPlayerInfoUpdate(
                EnumSet.of(WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED), entries));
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
