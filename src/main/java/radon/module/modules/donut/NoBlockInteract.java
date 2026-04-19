package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.PacketSendEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerInteractBlockC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

import java.util.Set;

public final class NoBlockInteract extends Module {
    private static final Set<Block> BLOCKED_BLOCKS = Set.of(
            Blocks.CHEST,
            Blocks.ENDER_CHEST,
            Blocks.TRAPPED_CHEST,
            Blocks.CRAFTING_TABLE,
            Blocks.ENCHANTING_TABLE,
            Blocks.ANVIL,
            Blocks.CHIPPED_ANVIL,
            Blocks.DAMAGED_ANVIL,
            Blocks.LECTERN,
            Blocks.BARREL,
            Blocks.SMITHING_TABLE,
            Blocks.FURNACE,
            Blocks.BLAST_FURNACE,
            Blocks.SMOKER,
            Blocks.SHULKER_BOX,
            Blocks.WHITE_SHULKER_BOX,
            Blocks.ORANGE_SHULKER_BOX,
            Blocks.MAGENTA_SHULKER_BOX,
            Blocks.LIGHT_BLUE_SHULKER_BOX,
            Blocks.YELLOW_SHULKER_BOX,
            Blocks.LIME_SHULKER_BOX,
            Blocks.PINK_SHULKER_BOX,
            Blocks.GRAY_SHULKER_BOX,
            Blocks.LIGHT_GRAY_SHULKER_BOX,
            Blocks.CYAN_SHULKER_BOX,
            Blocks.PURPLE_SHULKER_BOX,
            Blocks.BLUE_SHULKER_BOX,
            Blocks.BROWN_SHULKER_BOX,
            Blocks.GREEN_SHULKER_BOX,
            Blocks.RED_SHULKER_BOX,
            Blocks.BLACK_SHULKER_BOX
    );

    public NoBlockInteract() {
        super(EncryptedString.of("NoBlockInteract"),
                EncryptedString.of("Blocks container interactions while still letting pearls throw through them."),
                -1, Category.DONUT);
    }

    @EventListener
    public void onPacketSend(final PacketSendEvent event) {
        if (this.mc.player == null || this.mc.world == null) {
            return;
        }

        if (!(event.packet instanceof PlayerInteractBlockC2SPacket packet)) {
            return;
        }

        final BlockPos pos = packet.getBlockHitResult().getBlockPos();
        final Block block = this.mc.world.getBlockState(pos).getBlock();
        if (!BLOCKED_BLOCKS.contains(block)) {
            return;
        }

        if (this.mc.player.getMainHandStack().isOf(Items.ENDER_PEARL)) {
            event.cancel();
            this.mc.interactionManager.interactItem(this.mc.player, Hand.MAIN_HAND);
            this.mc.player.swingHand(Hand.MAIN_HAND);
            return;
        }

        if (this.mc.player.getOffHandStack().isOf(Items.ENDER_PEARL)) {
            event.cancel();
            this.mc.interactionManager.interactItem(this.mc.player, Hand.OFF_HAND);
            this.mc.player.swingHand(Hand.OFF_HAND);
            return;
        }

        event.cancel();
        this.mc.player.swingHand(Hand.MAIN_HAND);
    }
}
