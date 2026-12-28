package dev.litematica.autobuilder.placement;

import dev.litematica.autobuilder.config.AutoBuilderConfig;
import dev.litematica.autobuilder.utils.MathUtils;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Block Rotation Handler: sinh các góc nhìn ứng viên để block được đặt đúng hướng.
 * Mọi góc đều được áp dụng bằng cách đổi yaw/pitch của người chơi; chính client gửi gói xoay
 * hợp lệ ở tick kế tiếp (mod không tự tạo packet).
 */
public final class RotationHandler {
    public record Rotation(float yaw, float pitch) {
    }

    private static final float[] HORIZONTAL_YAWS = {0f, 90f, 180f, -90f};
    private static final float[] PITCHES = {0f, 90f, -90f};

    private RotationHandler() {
    }

    /** Góc nhìn trúng điểm target từ mắt eye. */
    public static Rotation lookAt(Vec3 eye, Vec3 target) {
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = MathUtils.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        pitch = (float) MathUtils.clamp(pitch, -90.0, 90.0);
        return new Rotation(yaw, pitch);
    }

    /**
     * STRICT: chỉ góc nhìn thật vào điểm click.
     * FLEXIBLE: góc hiện tại, góc nhìn thật, rồi các góc rời rạc (4 hướng x 3 độ nghiêng; 16 hướng nếu block dùng rotation 0-15).
     */
    public static List<Rotation> candidates(Vec3 eye, Vec3 hit, BlockState want, LocalPlayer player) {
        List<Rotation> list = new ArrayList<>();
        Rotation look = lookAt(eye, hit);

        if (AutoBuilderConfig.get().aimMode == AutoBuilderConfig.AimMode.STRICT) {
            list.add(look);
            return list;
        }

        list.add(new Rotation(player.getYRot(), player.getXRot()));
        list.add(look);

        for (float pitch : PITCHES) {
            for (float yaw : HORIZONTAL_YAWS) {
                list.add(new Rotation(yaw, pitch));
            }
        }
        if (want.hasProperty(BlockStateProperties.ROTATION_16)) {
            for (int i = 0; i < 16; i++) {
                list.add(new Rotation(MathUtils.wrapDegrees(i * 22.5f), 0f));
            }
        }
        return list;
    }

    public static void apply(LocalPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
    }

    public static boolean isAimed(LocalPlayer player, float yaw, float pitch) {
        return MathUtils.angleDelta(player.getYRot(), yaw) < 0.5f
                && Math.abs(player.getXRot() - pitch) < 0.5f;
    }
}
