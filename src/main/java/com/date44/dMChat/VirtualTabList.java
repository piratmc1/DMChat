package com.date44.dMChat;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.destroystokyo.paper.profile.ProfileProperty;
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
 * working) but are marked as unlisted. Virtual entries render the configured
 * cells: player cells reuse that player's skin head, and static text cells use
 * a gray placeholder head.
 */
final class VirtualTabList {
    private static final long FAKE_UUID_NAMESPACE = 0x444D434841540000L;
    private static final int FAKE_PING = 0;
    // Signed texture properties for virtual entry skins. Static text cells use
    // a solid gray placeholder, blank cells stay invisible.
    private static final String BLANK_SKIN_VALUE =
            "ewogICJ0aW1lc3RhbXAiIDogMTYyMzE2OTU1ODA0NiwKICAicHJvZmlsZUlkIiA6ICIwYTUzMDU0MTM4YWI0YjIyOTVhMGNlZmJiMGU4MmFkYiIsCiAgInByb2ZpbGVOYW1lIiA6ICJQX0hpc2lybyIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS9hNjdjODk0NTZlYTJmY2Q1OGNkZjU1N2MwMTM1NzYzMmQ0ZjBkMjhjNTFkZDBkOGY3OWE0YzczOTM1MmY3MWE3IiwKICAgICAgIm1ldGFkYXRhIiA6IHsKICAgICAgICAibW9kZWwiIDogInNsaW0iCiAgICAgIH0KICAgIH0KICB9Cn0=";
    private static final String BLANK_SKIN_SIGNATURE =
            "Om8MdEqpHhY+xV5ZM6GWzRePT/QKmMhKAf7E5HonxhwDSZT1OpbHcef2t/LpkfqSO1pIQo03K2UOtod+HP2i1Iof6i6BK5YsAyJDyZ/SiXjfkehaaS+T+pr4pWBxgVLq4CGEIKM4C6Mo57aLAx786hdSfxFHn+fKRrAKqSBGml58P3eJ0UKXOifwnO6qtZdVmRALkNXIRwm6mHMh10ANf/yoPZDkXSPa3sKcrDUIpX4oPKh86fUhcFUmLQvYQJfZ1r8GPkJY7153kiJWuLQEyyInlmdmFkiuA/Kf2FENmd6L/jWT+AubUuli3qh3iWffuoNbN8mNJtyL7BK/F60ZpDTShU0GV8D3pyR8UPCOGPY3sE83rZITXUvFsIU0VPEx0V+zPOwfXzsdHlMdgXTkc4EotiSEh30DJKhmIp7mw2O2++4wYP4ePXE4Nni71yLHVK8fx13R/obmwwVP1c/KQ1SPDa2/j9cXfdFgepQumPpj9ZyBNEegs6hx3eQ0AePsLwTC78SdBApHlqR0AwvBjGi6NT0XSiakkfQDLYJFPGOtaz8CFLJc+7AmQLrgWPc0gjBysXJlbpNhnBVT4j2ZDgFpcwOqiNhnmcW1DvN/JhwYHD27JUcFz49vyomBr9iJC3LaCLf96WX+5bQFbyjW1hiNBbR/N2Gp4voP9w+WPUc=";
    private static final String PLACEHOLDER_SKIN_VALUE =
            "ewogICJ0aW1lc3RhbXAiIDogMTc2NTg1MjQ1MjMyNiwKICAicHJvZmlsZUlkIiA6ICIzZDIxZTYyMTk2NzQ0Y2QwYjM3NjNkNTU3MWNlNGJlZSIsCiAgInByb2ZpbGVOYW1lIiA6ICJTcl83MUJsYWNrYmlyZCIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS9iNTQxMzdmMDY3NzI0NDQwMzQ3YzA2MGUzZGE2MWEyOWViNTUzMjg1OGVjN2Y5NTIxOGRjMWVjMjMyNjFlOGZlIgogICAgfQogIH0KfQ==";
    private static final String PLACEHOLDER_SKIN_SIGNATURE =
            "x5qw3itQjwf+RnTaRxO4yFCigZ//vyyH2050Fsv08uPX6BF3EPSQMCcv7qpQijxA2YK46xM7Mep3dK76euk/671M0eiRHKh6i3i9KwZOli4scfSYuy1bjQysIWOm+uIWVlIeWskerIfJHA6FqVDY+NAGB1o/uIXz61eqNB/DcP8034tggYhzcPeQAv1REWSde13YOqVDHh8eBsZ2JifT1GzV3X0KWx84GxXtKs18kLPpzckFH1BBcRxRoWHwG3LexRMNDLbSPaN+jSTWMo4aEI05Ar5h6j9PGLQhVUYfsZ6eHGsbwjqfOaEUzaI5lJzXqEBM667acvK5TLhwjX2fASnuCYtK5N403y/Sppl1DjaK9mlV11zAdUjHqFh9v03+1Z9ye9NKcQ1dBPAIOLmagu04xRmH6bm7iuKtJKoMqkKPnzzCkoAg0YV30zlvygr7jVOB+U4TI9PpIcjYPBW0HRVeBH+6lvZXji+PuhkhVE786rPmHsgnqFtNpNenMUWHFbGbpkrIxooZIdmUZqFFT/EhPggonu7mw8b+0dXqOjHeEnrAhqlV4gidNa84qt1zTc2LW6nRWc6iw1k7s7jHvjTDHvJ8GZvVxK9ht2wA2zfJbwXIkL3AglZH8Z5mvnaBM1hSknHKbsBq1+JtsavKI2Pyw1xqwCStgKVOx0YnXPI=";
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

    enum HeadStyle {
        PLAYER,
        GRAY,
        NONE
    }

    record Cell(Component displayName, UUID playerId, HeadStyle headStyle) {
        static Cell player(Component displayName, UUID playerId) {
            return new Cell(displayName, playerId, HeadStyle.PLAYER);
        }

        static Cell text(Component displayName) {
            return new Cell(displayName, null, HeadStyle.GRAY);
        }

        static Cell blank() {
            return new Cell(Component.empty(), null, HeadStyle.NONE);
        }
    }

    void send(Player viewer, List<Cell> cells) {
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
        List<CellKey> keys = new ArrayList<>(count);
        for (Cell cell : cells) {
            keys.add(new CellKey(cell.playerId(), cell.headStyle()));
        }
        if (state.fakeCount != count || !state.fakeKeys.equals(keys)) {
            if (state.fakeCount > 0) {
                sendFakeRemove(viewer, state.fakeCount);
            }
            state.fakeCount = count;
            state.fakeKeys = keys;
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

    private void sendFakeEntries(Player viewer, List<Cell> cells, boolean full) {
        int total = cells.size();
        List<WrapperPlayServerPlayerInfoUpdate.PlayerInfo> entries = new ArrayList<>(total);
        for (int index = 0; index < total; index++) {
            Cell cell = cells.get(index);
            Component displayName = cell.displayName();
            if (displayName == null) {
                displayName = Component.empty();
            }
            UserProfile profile = new UserProfile(fakeId(index), fakeName(index));
            switch (cell.headStyle()) {
                case PLAYER -> addPlayerSkin(profile, cell.playerId());
                case GRAY -> addSkin(profile, PLACEHOLDER_SKIN_VALUE, PLACEHOLDER_SKIN_SIGNATURE);
                case NONE -> addSkin(profile, BLANK_SKIN_VALUE, BLANK_SKIN_SIGNATURE);
            }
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
                    cell.headStyle() == HeadStyle.PLAYER));
        }
        EnumSet<WrapperPlayServerPlayerInfoUpdate.Action> actions = full
                ? EnumSet.copyOf(ADD_ACTIONS)
                : EnumSet.copyOf(UPDATE_ACTIONS);
        sendPacket(viewer, new WrapperPlayServerPlayerInfoUpdate(actions, entries));
    }

    private static void addPlayerSkin(UserProfile profile, UUID playerId) {
        if (playerId == null) {
            return;
        }
        Player player = Bukkit.getPlayer(playerId);
        if (player == null) {
            return;
        }
        for (ProfileProperty property : player.getPlayerProfile().getProperties()) {
            if ("textures".equals(property.getName())) {
                profile.getTextureProperties().add(new TextureProperty(
                        property.getName(),
                        property.getValue(),
                        property.getSignature()));
            }
        }
    }

    private static void addSkin(UserProfile profile, String value, String signature) {
        profile.getTextureProperties().add(new TextureProperty("textures", value, signature));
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

    private record CellKey(UUID playerId, HeadStyle headStyle) {
    }

    private static final class ViewerState {
        private final Set<UUID> hiddenReal = new HashSet<>();
        private List<CellKey> fakeKeys = List.of();
        private int fakeCount;
    }
}
