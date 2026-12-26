package test.xrayscan;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Vẽ khung quặng xuyên tường, bật/tắt bằng /xrayesp */
public class OreEsp {
    private static final int RADIUS = 32;     // chunk
    private static final int MAX_BOXES = 5000;
    private static final int CHUNKS_PER_TICK = 24;
    private record Box(BlockPos pos, int color) {}
    private static final List<Box> boxes = new ArrayList<>();
    public static boolean enabled = false;
    private static final List<Box> pending = new ArrayList<>();
    private static int cursor = 0;
    private static int originX, originZ;
    private static Object lastLevel;

    public static void tick(Minecraft client) {
        if (!enabled || client.level == null || client.player == null) return;
        scanStep(client);
        try (var ignored = client.collectPerTickGizmos()) {
            for (Box b : boxes) Gizmos.cuboid(b.pos(), GizmoStyle.stroke(b.color())).setAlwaysOnTop();
        }
    }

    private static int color(String name) {
        if (name.contains("diamond")) return 0xFF00FFFF;
        if (name.contains("emerald")) return 0xFF00FF00;
        if (name.contains("gold")) return 0xFFFFD700;
        if (name.contains("iron")) return 0xFFFFB38A;
        if (name.contains("redstone")) return 0xFFFF0000;
        if (name.contains("lapis")) return 0xFF3355FF;
        if (name.contains("copper")) return 0xFFFF7F00;
        if (name.equals("ancient_debris")) return 0xFFAA00FF;
        return 0; // than, thạch anh: bỏ qua cho đỡ rối
    }

    private static void scanStep(Minecraft client) {
        var level = client.level;
        if (level != lastLevel) { // đổi thế giới/chiều: xóa dữ liệu cũ
            lastLevel = level;
            boxes.clear();
            pending.clear();
            cursor = 0;
        }
        if (cursor == 0) {
            originX = client.player.chunkPosition().x;
            originZ = client.player.chunkPosition().z;
        }
        int side = RADIUS * 2 + 1;
        BlockPos me = client.player.blockPosition();
        for (int n = 0; n < CHUNKS_PER_TICK && cursor < side * side; n++, cursor++) {
            int cx = originX - RADIUS + cursor % side;
            int cz = originZ - RADIUS + cursor / side;
            LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk == null) continue;
            LevelChunkSection[] sections = chunk.getSections();
            for (int i = 0; i < sections.length; i++) {
                if (sections[i].hasOnlyAir() || !sections[i].maybeHas(st -> colorOf(st) != 0)) continue;
                int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++) {
                    int c = colorOf(sections[i].getBlockState(x, y, z));
                    if (c != 0) pending.add(new Box(new BlockPos(cx * 16 + x, baseY + y, cz * 16 + z), c));
                }
            }
            if (pending.size() > MAX_BOXES * 4) trim(me);
        }
        if (cursor >= side * side) {
            trim(me);
            boxes.clear();
            boxes.addAll(pending);
            pending.clear();
            cursor = 0;
        }
    }

    private static int colorOf(BlockState state) {
        return color(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
    }

    private static void trim(BlockPos me) {
        pending.sort((a, b) -> Double.compare(a.pos().distSqr(me), b.pos().distSqr(me)));
        if (pending.size() > MAX_BOXES) pending.subList(MAX_BOXES, pending.size()).clear();
    }
}
