package test.xrayscan;

import java.util.Map;
import java.util.TreeMap;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Đếm quặng mà server gửi cho client: /xrayscan */
public class XrayScan implements ClientModInitializer {
    private static final int RADIUS = 32; // bán kính tính theo chunk

    @Override
    public void onInitializeClient() {
        KeyMapping espKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.xrayscan.esp", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (espKey.consumeClick()) {
                OreEsp.enabled = !OreEsp.enabled;
                if (client.player != null) client.player.displayClientMessage(
                    Component.literal("Ore ESP: " + (OreEsp.enabled ? "BẬT" : "TẮT")), true);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(OreEsp::tick);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
            dispatcher.register(ClientCommandManager.literal("xrayesp").executes(ctx -> {
                OreEsp.enabled = !OreEsp.enabled;
                ctx.getSource().sendFeedback(Component.literal("Ore ESP: " + (OreEsp.enabled ? "BẬT" : "TẮT")));
                return 1;
            })));
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
            dispatcher.register(ClientCommandManager.literal("xrayscan")
                .executes(ctx -> scan(ctx.getSource()))));
    }

    private static int scan(FabricClientCommandSource source) {
        var level = source.getWorld();
        var player = source.getPlayer();
        var center = player.chunkPosition();
        Map<String, int[]> result = new TreeMap<>(); // {bị che kín, lộ ra}
        Map<String, BlockPos> nearest = new TreeMap<>();
        int chunks = 0;

        for (int cx = center.x - RADIUS; cx <= center.x + RADIUS; cx++) {
            for (int cz = center.z - RADIUS; cz <= center.z + RADIUS; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                chunks++;
                LevelChunkSection[] sections = chunk.getSections();
                for (int i = 0; i < sections.length; i++) {
                    if (sections[i].hasOnlyAir()) continue;
                    int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                    for (int x = 0; x < 16; x++)
                    for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++) {
                        BlockState state = sections[i].getBlockState(x, y, z);
                        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
                        if (!name.endsWith("_ore") && !name.equals("ancient_debris")) continue;
                        BlockPos pos = new BlockPos(cx * 16 + x, baseY + y, cz * 16 + z);
                        boolean exposed = false;
                        for (Direction d : Direction.values()) {
                            if (!level.getBlockState(pos.relative(d)).canOcclude()) { exposed = true; break; }
                        }
                        result.computeIfAbsent(name, k -> new int[2])[exposed ? 1 : 0]++;
                        if (!exposed) {
                            BlockPos old = nearest.get(name);
                            if (old == null || pos.distSqr(player.blockPosition()) < old.distSqr(player.blockPosition()))
                                nearest.put(name, pos);
                        }
                    }
                }
            }
        }

        source.sendFeedback(Component.literal("=== XrayScan: " + chunks + " chunk ==="));
        result.forEach((name, n) -> {
            BlockPos p = nearest.get(name);
            source.sendFeedback(Component.literal(name + ": che kín " + n[0] + ", lộ " + n[1]
                + (p == null ? "" : " | gần nhất " + p.toShortString())));
        });
        if (result.isEmpty()) source.sendFeedback(Component.literal("Không thấy quặng nào."));
        return 1;
    }
}
