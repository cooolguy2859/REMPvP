package dev.mcgee.rempvp;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.registry.Registries;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class RemPvPClient implements ClientModInitializer {
    private static final double ENTITY_SCAN_RADIUS = 40.0;
    private static final double EVENT_RANGE = 48.0;
    private static final long EVENT_LIFETIME_MS = 5_000L;
    private static final int ARROW_CLUSTER_THRESHOLD = 5;
    private static final Path ALLY_FILE =
            FabricLoader.getInstance().getConfigDir().resolve("rempvp-allies.txt");

    private static final Deque<ActivityEvent> EVENTS = new ArrayDeque<>();
    private static final Set<String> ALLY_NAMES = new LinkedHashSet<>();

    private static final Set<Block> TERRAIN_MARKERS = Set.of(
            Blocks.CHEST, Blocks.BARREL, Blocks.FURNACE, Blocks.CRAFTING_TABLE,
            Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS,
            Blocks.OBSIDIAN, Blocks.REDSTONE_WIRE, Blocks.REPEATER, Blocks.COMPARATOR,
            Blocks.PISTON, Blocks.STICKY_PISTON, Blocks.DISPENSER, Blocks.DROPPER,
            Blocks.TRIPWIRE, Blocks.TRIPWIRE_HOOK, Blocks.STONE_PRESSURE_PLATE,
            Blocks.IRON_DOOR, Blocks.IRON_TRAPDOOR
    );

    private static final Set<String> MECHANISM_BLOCK_PATHS = Set.of(
            "redstone_wire", "repeater", "comparator",
            "piston", "sticky_piston", "dispenser", "dropper", "crafter",
            "tripwire", "tripwire_hook", "lever",
            "redstone_torch", "redstone_wall_torch", "redstone_block",
            "observer", "hopper", "redstone_lamp", "target", "daylight_detector",
            "detector_rail", "activator_rail", "powered_rail", "tnt"
    );
    private static final Map<String, Long> RECENT_BLOCK_ALERTS = new HashMap<>();
    private static final Map<String, Long> RECENT_EVENT_ALERTS = new HashMap<>();

    private static boolean hudEnabled = true;
    private static boolean escapeScoreEnabled = true;
    private static long clientTicks;
    private static long lastParticleEvent;
    private static long lastTerrainAlert;
    private static long lastArrowAlert;
    private static long lastRedstoneAlert;
    private static int minecartCount;
    private static int armorStandCount;
    private static int arrowCount;
    private static int terrainMarkerCount;
    private static SiteSuggestion bestSite;

    private record ActivityEvent(String label, double x, double y, double z, long createdAt) {}
    private record SiteSuggestion(int x, int y, int z, int score, boolean waterNearby) {}

    @Override
    public void onInitializeClient() {
        loadAllies();
        ClientTickEvents.END_CLIENT_TICK.register(RemPvPClient::onEndClientTick);
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> renderEscapeSiteScore(drawContext));
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> renderToastNotifications(drawContext, MinecraftClient.getInstance()));
        registerCommands();
    }

    private static void onEndClientTick(MinecraftClient client) {
        clientTicks++;
        pruneEvents();

        if (client.player == null || client.world == null) {
            return;
        }

        if (clientTicks % 10 == 0) {
            scanEntities(client);
        }
        if (clientTicks % 40 == 0) {
            scanRedstoneCluster(client);
        }
        if (clientTicks % 100 == 0) {
            scanTerrain(client);
            bestSite = findBestEscapeSite(client);
        }
    }

    private static void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("rempvp")
                    .then(ClientCommandManager.literal("hud").executes(context -> {
                        hudEnabled = !hudEnabled;
                        context.getSource().sendFeedback(Text.literal(
                                "REM PvP HUD " + (hudEnabled ? "enabled" : "disabled")));
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("scan").executes(context -> {
                        MinecraftClient client = MinecraftClient.getInstance();
                        scanEntities(client);
                        scanTerrain(client);
                        bestSite = findBestEscapeSite(client);
                        context.getSource().sendFeedback(Text.literal("REM PvP scan refreshed."));
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("score")
                            .executes(context -> {
                                escapeScoreEnabled = !escapeScoreEnabled;
                                context.getSource().sendFeedback(Text.literal(
                                        "Escape-site score " + (escapeScoreEnabled ? "enabled" : "disabled")));
                                return 1;
                            })
                            .then(ClientCommandManager.literal("on").executes(context -> {
                                escapeScoreEnabled = true;
                                context.getSource().sendFeedback(Text.literal("Escape-site score enabled."));
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("off").executes(context -> {
                                escapeScoreEnabled = false;
                                context.getSource().sendFeedback(Text.literal("Escape-site score disabled."));
                                return 1;
                            })))
                    .then(ClientCommandManager.literal("status").executes(context -> {
                        context.getSource().sendFeedback(Text.literal(
                                "Minecarts: " + minecartCount
                                        + " | Armor stands: " + armorStandCount
                                        + " | Arrows: " + arrowCount));
                        context.getSource().sendFeedback(Text.literal(
                                "Loaded-area terrain markers: " + terrainMarkerCount));
                        return 1;
                    }))
            );

            dispatcher.register(ClientCommandManager.literal("remally")
                    .then(ClientCommandManager.literal("add")
                            .then(ClientCommandManager.argument("player", StringArgumentType.word())
                                    .executes(context -> {
                                        String name = StringArgumentType.getString(context, "player").trim();
                                        ALLY_NAMES.add(name.toLowerCase(Locale.ROOT));
                                        saveAllies();
                                        context.getSource().sendFeedback(Text.literal("Added ally: " + name));
                                        return 1;
                                    })))
                    .then(ClientCommandManager.literal("remove")
                            .then(ClientCommandManager.argument("player", StringArgumentType.word())
                                    .executes(context -> {
                                        String name = StringArgumentType.getString(context, "player").trim();
                                        boolean removed = ALLY_NAMES.remove(name.toLowerCase(Locale.ROOT));
                                        if (removed) saveAllies();
                                        context.getSource().sendFeedback(Text.literal(
                                                removed ? "Removed ally: " + name : "Ally not found: " + name));
                                        return removed ? 1 : 0;
                                    })))
                    .then(ClientCommandManager.literal("list").executes(context -> {
                        context.getSource().sendFeedback(Text.literal(
                                ALLY_NAMES.isEmpty() ? "No allies saved." : "Allies: " + String.join(", ", ALLY_NAMES)));
                        return ALLY_NAMES.size();
                    }))
                    .then(ClientCommandManager.literal("clear").executes(context -> {
                        ALLY_NAMES.clear();
                        saveAllies();
                        context.getSource().sendFeedback(Text.literal("Cleared saved allies."));
                        return 1;
                    }))
            );

        });
    }

    private static void scanEntities(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            return;
        }

        Box scanBox = client.player.getBoundingBox().expand(ENTITY_SCAN_RADIUS);
        List<Entity> nearby = client.world.getOtherEntities(
                client.player, scanBox, entity -> !entity.isRemoved());

        int carts = 0;
        int stands = 0;
        int projectiles = 0;
        Entity nearestStand = null;
        Entity nearestProjectile = null;
        double nearestStandDistance = Double.MAX_VALUE;
        double nearestProjectileDistance = Double.MAX_VALUE;

        for (Entity entity : nearby) {
            if (entity instanceof MinecartEntity) carts++;
            if (entity instanceof ArmorStandEntity) {
                stands++;
                double distance = client.player.squaredDistanceTo(entity);
                if (distance < nearestStandDistance) {
                    nearestStandDistance = distance;
                    nearestStand = entity;
                }
            }
            if (entity instanceof PersistentProjectileEntity) {
                projectiles++;
                double distance = client.player.squaredDistanceTo(entity);
                if (distance < nearestProjectileDistance) {
                    nearestProjectileDistance = distance;
                    nearestProjectile = entity;
                }
            }
        }

        if (stands > armorStandCount && nearestStand != null) {
            addEvent("Armor stands nearby: " + stands,
                    nearestStand.getX(), nearestStand.getY(), nearestStand.getZ());
        }
        if (projectiles > arrowCount && nearestProjectile != null) {
            addEvent("Arrows / tridents nearby: " + projectiles,
                    nearestProjectile.getX(), nearestProjectile.getY(), nearestProjectile.getZ());
        }

        minecartCount = carts;
        armorStandCount = stands;
        arrowCount = projectiles;
    }

    private static void scanTerrain(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            return;
        }

        BlockPos origin = client.player.getBlockPos();
        int count = 0;

        for (int x = -12; x <= 12; x += 2) {
            for (int y = -5; y <= 5; y += 2) {
                for (int z = -12; z <= 12; z += 2) {
                    int bx = origin.getX() + x;
                    int bz = origin.getZ() + z;
                    if (!client.world.isChunkLoaded(bx >> 4, bz >> 4)) {
                        continue;
                    }
                    BlockPos pos = new BlockPos(bx, origin.getY() + y, bz);
                    if (TERRAIN_MARKERS.contains(client.world.getBlockState(pos).getBlock())) {
                        count++;
                    }
                }
            }
        }

        terrainMarkerCount = count;
        long now = System.currentTimeMillis();
        if (count >= 7 && now - lastTerrainAlert > 15_000L) {
            lastTerrainAlert = now;
            addEvent("Unusual block pattern in loaded terrain (" + count + " markers)",
                    origin.getX(), origin.getY(), origin.getZ());
        }
    }

    private static boolean isRedstoneMechanism(BlockState state) {
        String path = Registries.BLOCK.getId(state.getBlock()).getPath();
        return MECHANISM_BLOCK_PATHS.contains(path)
                || path.endsWith("_pressure_plate")
                || path.endsWith("_button")
                || path.endsWith("_door")
                || path.endsWith("_trapdoor");
    }

    private static void scanRedstoneCluster(MinecraftClient client) {
        if (client.player == null || client.world == null) return;

        BlockPos origin = client.player.getBlockPos();
        int mechanisms = 0;
        int wiring = 0;
        for (int x = -12; x <= 12; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = -12; z <= 12; z++) {
                    int bx = origin.getX() + x;
                    int bz = origin.getZ() + z;
                    if (!client.world.isChunkLoaded(bx >> 4, bz >> 4)) continue;

                    BlockPos pos = new BlockPos(bx, origin.getY() + y, bz);
                    BlockState state = client.world.getBlockState(pos);
                    if (isRedstoneMechanism(state)) {
                        mechanisms++;
                        String path = Registries.BLOCK.getId(state.getBlock()).getPath();
                        if (path.equals("redstone_wire") || path.equals("repeater")
                                || path.equals("comparator") || path.equals("tripwire")
                                || path.equals("tripwire_hook")) {
                            wiring++;
                        }
                    }
                }
            }
        }

        long now = System.currentTimeMillis();
        if (mechanisms >= 8 && wiring >= 2 && now - lastRedstoneAlert > 18_000L) {
            lastRedstoneAlert = now;
            addEvent("Dense redstone setup nearby (possible piston / tripwire trap)",
                    origin.getX(), origin.getY(), origin.getZ());
        }
    }

    private static SiteSuggestion findBestEscapeSite(MinecraftClient client) {
        if (client.player == null || client.world == null) {
            return null;
        }

        BlockPos origin = client.player.getBlockPos();
        SiteSuggestion best = null;

        for (int dx = -16; dx <= 16; dx += 4) {
            for (int dy = -8; dy <= 8; dy += 4) {
                for (int dz = -16; dz <= 16; dz += 4) {
                    BlockPos pos = origin.add(dx, dy, dz);
                    if (!client.world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
                        continue;
                    }

                    if (!client.world.getBlockState(pos).isAir()
                            || !client.world.getBlockState(pos.up()).isAir()) {
                        continue;
                    }

                    BlockPos floorPos = pos.down();
                    if (!client.world.getBlockState(floorPos).isSolidBlock(client.world, floorPos)) {
                        continue;
                    }

                    int score = 25;
                    if (!client.world.getBlockState(pos.up(2)).isAir()) {
                        score += 15;
                    }

                    int sideCover = 0;
                    boolean water = false;
                    boolean lava = false;
                    BlockPos[] sides = {
                            pos.north(), pos.south(), pos.east(), pos.west()
                    };
                    for (BlockPos side : sides) {
                        BlockState state = client.world.getBlockState(side);
                        if (state.isSolidBlock(client.world, side)) {
                            sideCover++;
                        }
                        if (state.isOf(Blocks.WATER)) {
                            water = true;
                        }
                        if (state.isOf(Blocks.LAVA)) {
                            lava = true;
                        }
                    }

                    score += sideCover * 8;
                    if (water) {
                        score += 10;
                    }
                    if (lava) {
                        score -= 60;
                    }

                    if (best == null || score > best.score()) {
                        best = new SiteSuggestion(pos.getX(), pos.getY(), pos.getZ(),
                                Math.max(0, Math.min(100, score)), water);
                    }
                }
            }
        }

        return best;
    }

    private static boolean isAlly(PlayerEntity player) {
        if (player == null) {
            return false;
        }
        return ALLY_NAMES.contains(player.getGameProfile().getName().toLowerCase(Locale.ROOT));
    }

    /**
     * Block sounds and particles do not include the player UUID.
     * Suppress those alerts when a saved ally is close to the event position.
     */
    private static boolean isAllyNear(double x, double y, double z, double radius) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            return false;
        }

        double radiusSquared = radius * radius;
        for (PlayerEntity other : client.world.getPlayers()) {
            if (other == client.player || !isAlly(other)) {
                continue;
            }
            if (other.squaredDistanceTo(x, y, z) <= radiusSquared) {
                return true;
            }
        }
        return false;
    }

    public static void onSound(double x, double y, double z, String soundPath, float volume) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || volume < 0.06f) {
            return;
        }
        if (client.player.squaredDistanceTo(x, y, z) > EVENT_RANGE * EVENT_RANGE) {
            return;
        }

        String path = soundPath.toLowerCase(Locale.ROOT);
        if (path.contains("step")) {
            // The local player's own step sound is normally emitted at their position.
            if (client.player.squaredDistanceTo(x, y, z) <= 6.25) return;
            if (isAllyNear(x, y, z, 4.0)) return;
        }

        boolean blockActivitySound = path.contains("break")
                || path.contains("hit") || path.contains("dig");
        if (blockActivitySound && isAllyNear(x, y, z, 6.0)) {
            return;
        }

        String label = null;
        if (path.contains("step")) {
            label = "Footsteps";
        } else if (path.contains("break")) {
            label = "Block breaking sound";
        } else if (path.contains("hit") || path.contains("dig")) {
            label = "Block hit/mining sound";
        } else if (path.contains("minecart")) {
            label = "Minecart sound";
        }

        if (label != null) {
            addEvent(label, x, y, z);
        }
    }

    public static void onBlockBreak(BlockPos pos, int progress, int breakerEntityId) {
        if (progress < 0) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.player.squaredDistanceTo(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                > EVENT_RANGE * EVENT_RANGE) {
            return;
        }

        // The server packet identifies which entity is breaking this block.
        // Prefer that exact player identity over guessing from sound position.
        Entity breaker = client.world.getEntityById(breakerEntityId);
        if (breaker instanceof PlayerEntity player) {
            if (isAlly(player)) {
                return;
            }
        } else if (isAllyNear(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6.0)) {
            // Fallback if the breaker's entity has not been loaded on the client yet.
            return;
        }

        addEvent("Block-breaking progress", pos.getX(), pos.getY(), pos.getZ());
    }

    public static void onBlockUpdate(BlockPos pos, BlockState state) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || client.player.squaredDistanceTo(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                > EVENT_RANGE * EVENT_RANGE || !isRedstoneMechanism(state)) {
            return;
        }

        long now = System.currentTimeMillis();
        String key = pos.asLong() + ":" + Registries.BLOCK.getId(state.getBlock());
        long previous = RECENT_BLOCK_ALERTS.getOrDefault(key, 0L);
        if (now - previous < 1_000L) return;
        RECENT_BLOCK_ALERTS.put(key, now);
        if (RECENT_BLOCK_ALERTS.size() > 512) {
            RECENT_BLOCK_ALERTS.entrySet().removeIf(entry -> now - entry.getValue() > 15_000L);
        }

        String path = Registries.BLOCK.getId(state.getBlock()).getPath().replace('_', ' ');
        addEvent("Redstone update: " + path, pos.getX(), pos.getY(), pos.getZ());
    }

    public static void onBlockParticle(World world, double x, double y, double z) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != world || client.player == null) {
            return;
        }
        if (client.player.squaredDistanceTo(x, y, z) > EVENT_RANGE * EVENT_RANGE) {
            return;
        }
        // Block particles generated by an ally mining nearby should not create enemy alerts.
        if (isAllyNear(x, y, z, 6.0)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastParticleEvent < 700L) {
            return;
        }
        lastParticleEvent = now;
        addEvent("Block particles", x, y, z);
    }

    private static void addEvent(String label, double x, double y, double z) {
        long now = System.currentTimeMillis();
        long previous = RECENT_EVENT_ALERTS.getOrDefault(label, 0L);
        if (now - previous < 850L) return;
        RECENT_EVENT_ALERTS.put(label, now);
        if (RECENT_EVENT_ALERTS.size() > 128) {
            RECENT_EVENT_ALERTS.entrySet().removeIf(entry -> now - entry.getValue() > 10_000L);
        }

        EVENTS.addLast(new ActivityEvent(label, x, y, z, now));
        while (EVENTS.size() > 12) {
            EVENTS.removeFirst();
        }
    }

    private static void pruneEvents() {
        long cutoff = System.currentTimeMillis() - EVENT_LIFETIME_MS;
        while (!EVENTS.isEmpty() && EVENTS.peekFirst().createdAt() < cutoff) {
            EVENTS.removeFirst();
        }
    }

    private static void loadAllies() {
        ALLY_NAMES.clear();
        if (!Files.exists(ALLY_FILE)) return;
        try {
            for (String line : Files.readAllLines(ALLY_FILE, StandardCharsets.UTF_8)) {
                String name = line.trim().toLowerCase(Locale.ROOT);
                if (!name.isBlank()) ALLY_NAMES.add(name);
            }
        } catch (IOException exception) {
            System.err.println("[REM PvP] Could not load allies: " + exception.getMessage());
        }
    }

    private static void saveAllies() {
        try {
            Files.createDirectories(ALLY_FILE.getParent());
            Files.write(ALLY_FILE, ALLY_NAMES, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            System.err.println("[REM PvP] Could not save allies: " + exception.getMessage());
        }
    }

    private static String directionTo(double x, double z, MinecraftClient client) {
        if (client.player == null) {
            return "Unknown";
        }

        double dx = x - client.player.getX();
        double dz = z - client.player.getZ();

        // Minecraft coordinates: negative Z is north, positive Z is south.
        // Divide the compass into eight 45-degree sectors.
        double angle = Math.toDegrees(Math.atan2(dx, -dz));
        angle = (angle + 360.0) % 360.0;
        int sector = (int) Math.floor((angle + 22.5) / 45.0) % 8;

        return new String[]{
                "North", "Northeast", "East", "Southeast",
                "South", "Southwest", "West", "Northwest"
        }[sector];
    }

    private static boolean hasWaterBucket(MinecraftClient client) {
        if (client.player == null) {
            return false;
        }
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            if (client.player.getInventory().getStack(i).isOf(Items.WATER_BUCKET)) {
                return true;
            }
        }
        return false;
    }

    private static void renderToastNotifications(DrawContext context, MinecraftClient client) {
        if (!hudEnabled || client.player == null || client.world == null || EVENTS.isEmpty()) return;

        int screenWidth = client.getWindow().getScaledWidth();
        int y = 10;
        int shown = 0;
        for (var iterator = EVENTS.descendingIterator(); iterator.hasNext() && shown < 4;) {
            ActivityEvent event = iterator.next();
            double dx = event.x() - client.player.getX();
            double dy = event.y() - client.player.getY();
            double dz = event.z() - client.player.getZ();
            int distance = (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));

            String message = event.label() + "  " 
                    + directionTo(event.x(), event.z(), client);
            if (message.length() > 43) message = message.substring(0, 40) + "...";
            int width = Math.min(245, client.textRenderer.getWidth(message) + 18);
            int x = screenWidth - width - 10;
            int height = 19;

            context.fill(x, y, x + width, y + height, 0xCC11131B);
            int stripe = event.label().toLowerCase(Locale.ROOT).contains("redstone")
                    || event.label().toLowerCase(Locale.ROOT).contains("trap") ? 0xFFFF9A45 : 0xFFB58AFF;
            context.fill(x, y, x + 3, y + height, stripe);
            context.drawTextWithShadow(client.textRenderer, message, x + 8, y + 6, 0xFFF4F1FA);
            y += height + 4;
            shown++;
        }
    }

    private static void renderEscapeSiteScore(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!escapeScoreEnabled || client.player == null || client.world == null || bestSite == null) {
            return;
        }

        String label = "Escape-site score: " + bestSite.score()
                + "  (" + bestSite.x() + ", " + bestSite.y() + ", " + bestSite.z() + ")";
        int x = 8;
        int y = 8;
        int width = client.textRenderer.getWidth(label) + 14;
        context.fill(x, y, x + width, y + 18, 0xB5101018);
        context.fill(x, y, x + 2, y + 18, 0xFFB58AFF);
        context.drawTextWithShadow(client.textRenderer, label, x + 7, y + 5, 0xFFE8E5F0);
    }}
