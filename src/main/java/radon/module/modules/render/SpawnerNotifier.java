package radon.module.modules.render;

import radon.event.EventListener;
import radon.event.events.Render3DEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.Setting;
import radon.util.BlockUtil;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import java.awt.Color;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

public final class SpawnerNotifier extends Module {
   private final BooleanSetting sound = new BooleanSetting(EncryptedString.of("Sound"), true);
   private final BooleanSetting toasts = new BooleanSetting(EncryptedString.of("Toast"), true);
   private final BooleanSetting tracers = new BooleanSetting(EncryptedString.of("Tracers"), true);
   private final Set<BlockPos> detectedSpawners = ConcurrentHashMap.newKeySet();
   private final Set<BlockPos> notifiedSpawners = new HashSet();

   public SpawnerNotifier() {
      super(EncryptedString.of("SpawnerNotifier"), EncryptedString.of("Notifies you when a spawner is found"), -1, Category.RENDER);
      this.addSettings(new Setting[]{this.sound, this.toasts, this.tracers});
   }

   public void onEnable() {
      this.detectedSpawners.clear();
      this.notifiedSpawners.clear();
      super.onEnable();
   }

   @EventListener
   public void onTick(TickEvent event) {
      if (this.mc.world != null && this.mc.player != null) {
         Iterator var2 = BlockUtil.getLoadedChunks().toList().iterator();

         while(var2.hasNext()) {
            WorldChunk chunk = (WorldChunk)var2.next();
            Iterator var4 = chunk.getBlockEntityPositions().iterator();

            while(var4.hasNext()) {
               BlockPos pos = (BlockPos)var4.next();
               BlockEntity be = this.mc.world.getBlockEntity(pos);
               if (be instanceof MobSpawnerBlockEntity && this.detectedSpawners.add(pos)) {
                  this.notifySpawner((MobSpawnerBlockEntity)be, pos);
               }
            }
         }

      }
   }

   private void notifySpawner(MobSpawnerBlockEntity spawner, BlockPos pos) {
      if (!this.notifiedSpawners.contains(pos)) {
         this.notifiedSpawners.add(pos);
         if (this.sound.getValue()) {
            this.mc.getSoundManager().play(PositionedSoundInstance.master((SoundEvent)SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.0F, 1.0F));
         }

         if (this.toasts.getValue()) {
            String mob = this.getMobName(spawner);
            CustomToast.show(this.getMobIcon(spawner), "Spawner Detected!", mob + " @ " + pos.getX() + ", " + pos.getZ());
         }

      }
   }

   private String getMobName(MobSpawnerBlockEntity spawner) {
      try {
         return spawner.getLogic().getRenderedEntity(this.mc.world, spawner.getPos()).getType().getName().getString();
      } catch (Exception var3) {
         return "Mob Spawner";
      }
   }

   private Item getMobIcon(MobSpawnerBlockEntity spawner) {
      try {
         String name = this.getMobName(spawner).toLowerCase();
         if (name.contains("zombie")) {
            return Items.ZOMBIE_SPAWN_EGG;
         }

         if (name.contains("skeleton")) {
            return Items.SKELETON_SPAWN_EGG;
         }

         if (name.contains("spider")) {
            return Items.SPIDER_SPAWN_EGG;
         }

         if (name.contains("blaze")) {
            return Items.BLAZE_SPAWN_EGG;
         }

         if (name.contains("creeper")) {
            return Items.CREEPER_SPAWN_EGG;
         }

         if (name.contains("enderman")) {
            return Items.ENDERMAN_SPAWN_EGG;
         }

         if (name.contains("silverfish")) {
            return Items.SILVERFISH_SPAWN_EGG;
         }

         if (name.contains("piglin")) {
            return Items.PIGLIN_SPAWN_EGG;
         }

         if (name.contains("magma")) {
            return Items.MAGMA_CUBE_SPAWN_EGG;
         }

         if (name.contains("slime")) {
            return Items.SLIME_SPAWN_EGG;
         }

         if (name.contains("husk")) {
            return Items.HUSK_SPAWN_EGG;
         }

         if (name.contains("stray")) {
            return Items.STRAY_SPAWN_EGG;
         }

         if (name.contains("cave")) {
            return Items.CAVE_SPIDER_SPAWN_EGG;
         }
      } catch (Exception var3) {
      }

      return Items.SPAWNER;
   }

   public static Color getRainbow(int speed, int offset) {
      float hue = (float)((System.currentTimeMillis() + (long)offset) % ((long)speed * 1000L)) / (float)((long)speed * 1000L);
      return Color.getHSBColor(hue, 1.0F, 1.0F);
   }

   @EventListener
   public void onRender3D(Render3DEvent event) {
      if (!this.detectedSpawners.isEmpty()) {
         Camera cam = RenderUtils.getCamera();
         Vec3d camPos = cam.getPos();
         Color rainbow = getRainbow(5, 0);
         event.matrixStack.push();
         event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cam.getPitch()));
         event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(cam.getYaw() + 180.0F));
         Iterator var5 = this.detectedSpawners.iterator();

         while(var5.hasNext()) {
            BlockPos pos = (BlockPos)var5.next();
            double dx = (double)pos.getX() - camPos.x;
            double dy = (double)pos.getY() - camPos.y;
            double dz = (double)pos.getZ() - camPos.z;
            RenderUtils.renderFilledBox(event.matrixStack, (float)dx, (float)dy, (float)dz, (float)(dx + 1.0D), (float)(dy + 1.0D), (float)(dz + 1.0D), new Color(rainbow.getRed(), rainbow.getGreen(), rainbow.getBlue(), 125));
            if (this.tracers.getValue()) {
               Vec3d start = (new Vec3d(0.0D, 0.0D, 150.0D)).rotateX(-((float)Math.toRadians((double)cam.getPitch()))).rotateY(-((float)Math.toRadians((double)cam.getYaw())));
               RenderUtils.renderLine(event.matrixStack, rainbow, start, new Vec3d(dx + 0.5D, dy + 0.5D, dz + 0.5D));
            }
         }

         event.matrixStack.pop();
      }
   }
}
