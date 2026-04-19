package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.SetBlockStateEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class SpawnerProtect extends Module {
    private final NumberSetting scanRadius = new NumberSetting(EncryptedString.of("Scan Radius"), 4.0D, 48.0D, 24.0D, 1.0D);
    private final NumberSetting triggerRange = new NumberSetting(EncryptedString.of("Trigger Range"), 1.0D, 16.0D, 6.0D, 1.0D);
    private final BooleanSetting disconnect = new BooleanSetting(EncryptedString.of("Disconnect"), false);
    private final BooleanSetting toastFeedback = new BooleanSetting(EncryptedString.of("Toast"), true);

    private final Set<BlockPos> knownSpawners = ConcurrentHashMap.newKeySet();
    private final Set<String> alertKeys = ConcurrentHashMap.newKeySet();

    public SpawnerProtect() {
        super(EncryptedString.of("Spawner Protect"),
                EncryptedString.of("Alerts when another player gets close enough to one of your nearby spawners"),
                -1,
                Category.DONUT);
        this.addSettings(scanRadius, triggerRange, disconnect, toastFeedback);
    }

    @Override
    public void onEnable() {
        knownSpawners.clear();
        alertKeys.clear();
        scanNearbySpawners();
    }

    @EventListener
    public void onBlockUpdate(SetBlockStateEvent event) {
        if (event.newState.isOf(Blocks.SPAWNER)) {
            knownSpawners.add(event.pos.toImmutable());
        } else if (event.oldState.isOf(Blocks.SPAWNER)) {
            knownSpawners.remove(event.pos);
        }
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.getNetworkHandler() == null) {
            return;
        }

        if (mc.player.age % 40 == 0) {
            scanNearbySpawners();
        }

        double scanRange = scanRadius.getValue();
        double trigger = triggerRange.getValue();
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || player.isSpectator()) {
                continue;
            }

            if (player.distanceTo(mc.player) > scanRange * 2.0D) {
                continue;
            }

            for (BlockPos spawnerPos : new HashSet<>(knownSpawners)) {
                if (!mc.world.getBlockState(spawnerPos).isOf(Blocks.SPAWNER)) {
                    knownSpawners.remove(spawnerPos);
                    continue;
                }

                if (mc.player.squaredDistanceTo(spawnerPos.toCenterPos()) > scanRange * scanRange) {
                    continue;
                }

                if (player.getPos().distanceTo(spawnerPos.toCenterPos()) > trigger) {
                    continue;
                }

                String key = player.getUuid() + ":" + spawnerPos.asLong();
                if (!alertKeys.add(key)) {
                    continue;
                }

                String subtitle = player.getName().getString() + " near spawner " + spawnerPos.getX() + ", " + spawnerPos.getZ();
                if (toastFeedback.getValue()) {
                    CustomToast.show(Items.SPAWNER, "Spawner Protect", subtitle);
                }

                if (disconnect.getValue()) {
                    mc.getNetworkHandler().getConnection().disconnect(Text.of("[Spawner Protect] " + subtitle));
                    this.toggle();
                    return;
                }
            }
        }
    }

    private void scanNearbySpawners() {
        if (mc.player == null || mc.world == null) {
            return;
        }

        int radius = scanRadius.getIntValue();
        BlockPos center = mc.player.getBlockPos();
        Set<BlockPos> freshSpawners = new HashSet<>();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = center.add(x, y, z);
                    if (mc.world.getBlockState(pos).isOf(Blocks.SPAWNER)) {
                        freshSpawners.add(pos.toImmutable());
                    }
                }
            }
        }

        knownSpawners.clear();
        knownSpawners.addAll(freshSpawners);
    }
}
