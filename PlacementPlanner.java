package dev.litematica.autobuilder.placement;

import dev.litematica.autobuilder.config.AutoBuilderConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Smart Placement: tìm (block để click, mặt, điểm trúng, góc nhìn) sao cho CHÍNH logic đặt block
 * của Minecraft ({@code Block#getStateForPlacement}) cho ra đúng trạng thái trong schematic.
 * <p>
 * Ràng buộc để giữ tương thích server:
 * <ul>
 *   <li>Phải trong tầm với (trừ biên an toàn) của người chơi.</li>
 *   <li>Phải có tia nhìn thẳng (không xuyên block) tới mặt được click.</li>
 *   <li>Không click vào block có hành động sử dụng (không giả lập sneak).</li>
 * </ul>
 * Item cần đặt PHẢI đang nằm trên tay chính khi gọi {@link #plan}.
 */
public final class PlacementPlanner {
    private record Click(BlockPos clickPos, Direction face) {
    }

    private static final double[][] OFFSETS = {
            {0, 0}, {0.25, 0}, {-0.25, 0}, {0, 0.25}, {0, -0.25},
            {0.25, 0.25}, {0.25, -0.25}, {-0.25, 0.25}, {-0.25, -0.25}
    };

    public Optional<PlacementPlan> plan(Minecraft mc, BlockPos target, BlockState want) {
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) {
            return Optional.empty();
        }

        AutoBuilderConfig cfg = AutoBuilderConfig.get();
        Vec3 eye = player.getEyePosition(1.0F);
        double reach = Math.max(1.0, player.blockInteractionRange() - cfg.reachMargin);
        BlockState have = level.getBlockState(target);
        List<Click> clicks = collectClicks(level, target, have, want, eye);

        final float originalYaw = player.getYRot();
        final float originalPitch = player.getXRot();

        try {
            for (Click click : clicks) {
                for (Vec3 hit : hitPoints(click.clickPos(), click.face())) {
                    if (eye.distanceTo(hit) > reach) {
                        continue;
                    }
                    if (!hasLineOfSight(level, player, eye, hit, click.clickPos(), click.face())) {
                        continue;
                    }

                    for (RotationHandler.Rotation rotation : RotationHandler.candidates(eye, hit, want, player)) {
                        // Tạm đổi góc nhìn để Minecraft tính trạng thái đặt, rồi khôi phục ở finally.
                        player.setYRot(rotation.yaw());
                        player.setXRot(rotation.pitch());

                        BlockHitResult hitResult = new BlockHitResult(hit, click.face(), click.clickPos(), false);
                        BlockPlaceContext context = new BlockPlaceContext(
                                new UseOnContext(player, InteractionHand.MAIN_HAND, hitResult));

                        if (!target.equals(context.getClickedPos()) || !have.canBeReplaced(context)) {
                            continue;
                        }

                        BlockState placed = want.getBlock().getStateForPlacement(context);
                        if (placed == null
                                || !BlockStateValidator.placementMatches(placed, want)
                                || !placed.canSurvive(level, target)) {
                            continue;
                        }

                        return Optional.of(new PlacementPlan(
                                target, click.clickPos(), click.face(), hit, eye,
                                rotation.yaw(), rotation.pitch()));
                    }
                }
            }
        } finally {
            player.setYRot(originalYaw);
            player.setXRot(originalPitch);
        }
        return Optional.empty();
    }

    private List<Click> collectClicks(ClientLevel level, BlockPos target, BlockState have, BlockState want, Vec3 eye) {
        List<Click> clicks = new ArrayList<>();

        // Ghép nửa slab thứ hai: click thẳng vào slab đang có ở đích.
        if (BlockStateValidator.isPartialDoubleSlab(have, want)) {
            for (Direction face : Direction.values()) {
                clicks.add(new Click(target, face));
            }
        }

        List<Click> neighbours = new ArrayList<>();
        for (Direction toNeighbour : Direction.values()) {
            BlockPos neighbourPos = target.relative(toNeighbour);
            BlockState neighbour = level.getBlockState(neighbourPos);
            if (neighbour.isAir()
                    || !neighbour.getFluidState().isEmpty()
                    || InteractionFilter.isInteractive(neighbour)) {
                continue;
            }
            Direction face = toNeighbour.getOpposite();
            if (!neighbour.isFaceSturdy(level, neighbourPos, face)) {
                continue;
            }
            neighbours.add(new Click(neighbourPos, face));
        }
        neighbours.sort(Comparator.comparingDouble(c -> faceCenter(c.clickPos(), c.face()).distanceToSqr(eye)));
        clicks.addAll(neighbours);
        return clicks;
    }

    private static Vec3 faceCenter(BlockPos pos, Direction face) {
        return Vec3.atCenterOf(pos).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
    }

    /** 9 điểm trên mặt (tâm trước) để chọn nửa trên/dưới cho stairs, slab, trapdoor. */
    private static List<Vec3> hitPoints(BlockPos pos, Direction face) {
        Vec3 center = faceCenter(pos, face);
        Vec3 t1;
        Vec3 t2;
        switch (face.getAxis()) {
            case Y -> {
                t1 = new Vec3(1, 0, 0);
                t2 = new Vec3(0, 0, 1);
            }
            case X -> {
                t1 = new Vec3(0, 1, 0);
                t2 = new Vec3(0, 0, 1);
            }
            default -> {
                t1 = new Vec3(1, 0, 0);
                t2 = new Vec3(0, 1, 0);
            }
        }
        List<Vec3> points = new ArrayList<>(OFFSETS.length);
        for (double[] offset : OFFSETS) {
            points.add(center.add(t1.scale(offset[0])).add(t2.scale(offset[1])));
        }
        return points;
    }

    /** Tia từ mắt tới điểm click phải trúng đúng mặt đó (không bị block khác che). */
    public static boolean hasLineOfSight(ClientLevel level, LocalPlayer player, Vec3 eye, Vec3 hit,
                                         BlockPos clickPos, Direction face) {
        Vec3 direction = hit.subtract(eye);
        double length = direction.length();
        if (length < 1.0E-6) {
            return false;
        }
        Vec3 end = hit.add(direction.scale(0.03 / length));
        BlockHitResult result = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
        return result.getType() == HitResult.Type.BLOCK
                && result.getBlockPos().equals(clickPos)
                && result.getDirection() == face;
    }
}
