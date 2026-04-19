package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.ModeSetting;
import radon.module.setting.NumberSetting;
import radon.module.setting.Setting;
import radon.util.EncryptedString;
import radon.util.InventoryUtil;
import java.util.Iterator;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item.TooltipContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

public final class AutoSell extends Module {
   private final ModeSetting<AutoSell.Mode> mode;
   private final ModeSetting<AutoSell.Items> item;
   private final NumberSetting delay;
   private int delayCounter;
   private boolean isSlotProcessed;

   public AutoSell() {
      super(EncryptedString.of("Auto Sell"), EncryptedString.of("Automatically sells pickles"), -1, Category.DONUT);
      this.mode = new ModeSetting(EncryptedString.of("Mode"), AutoSell.Mode.SELL, AutoSell.Mode.class);
      this.item = new ModeSetting(EncryptedString.of("Item"), AutoSell.Items.SEAPICKLE, AutoSell.Items.class);
      this.delay = (new NumberSetting(EncryptedString.of("delay"), 0.0D, 20.0D, 2.0D, 1.0D)).getValue(EncryptedString.of("What should be delay in ticks"));
      this.addSettings(new Setting[]{this.mode, this.item, this.delay});
   }

   public void onEnable() {
      super.onEnable();
      this.delayCounter = 20;
   }

   public void onDisable() {
      super.onDisable();
   }

   @EventListener
   public void onTick(TickEvent event) {
      if (this.mc.player != null) {
         if (this.delayCounter > 0) {
            --this.delayCounter;
         } else {
            ScreenHandler fishHook;
            Item j;
            if (this.mode.getValue().equals(AutoSell.Mode.SELL)) {
               fishHook = this.mc.player.currentScreenHandler;
               if (!(this.mc.player.currentScreenHandler instanceof GenericContainerScreenHandler) || ((GenericContainerScreenHandler)fishHook).getRows() != 5) {
                  this.mc.getNetworkHandler().sendChatCommand("sell");
                  this.delayCounter = 20;
                  return;
               }

               if (InventoryUtil.getSlot(net.minecraft.item.Items.AIR) > 0) {
                  byte n;
                  do {
                     do {
                        n = 45;
                        j = ((ItemStack)this.mc.player.currentScreenHandler.getStacks().get(n)).getItem();
                     } while(j == net.minecraft.item.Items.AIR);
                  } while(!this.item.getValue().equals(AutoSell.Items.ALL) && !j.equals(this.getSelectedItem()));

                  this.mc.interactionManager.clickSlot(this.mc.player.currentScreenHandler.syncId, n, 1, SlotActionType.QUICK_MOVE, this.mc.player);
                  this.delayCounter = this.delay.getIntValue();
                  return;
               }

               this.mc.player.closeHandledScreen();
            } else {
               fishHook = this.mc.player.currentScreenHandler;
               if (!(this.mc.player.currentScreenHandler instanceof GenericContainerScreenHandler)) {
                  this.mc.getNetworkHandler().sendChatCommand("order " + this.getOrderCommand());
                  this.delayCounter = 20;
                  return;
               }

               if (((GenericContainerScreenHandler)fishHook).getRows() == 6) {
                  ItemStack stack = fishHook.getSlot(47).getStack();
                  if (stack.isOf(net.minecraft.item.Items.AIR)) {
                     this.delayCounter = 2;
                     return;
                  }

                  Iterator var9 = stack.getTooltip(TooltipContext.create(this.mc.world), this.mc.player, TooltipType.BASIC).iterator();

                  Object next;
                  String string;
                  do {
                     do {
                        if (!var9.hasNext()) {
                           for(int i = 0; i < 44; ++i) {
                              if (fishHook.getSlot(i).getStack().isOf(this.getSelectedItem())) {
                                 this.mc.interactionManager.clickSlot(this.mc.player.currentScreenHandler.syncId, i, 1, SlotActionType.QUICK_MOVE, this.mc.player);
                                 this.delayCounter = 10;
                                 return;
                              }
                           }

                           this.delayCounter = 40;
                           this.mc.player.closeHandledScreen();
                           return;
                        }

                        next = var9.next();
                        string = next.toString();
                     } while(!string.contains("Most Money Per Item"));
                  } while(!((Text)next).getStyle().toString().contains("white") && !string.contains("white"));

                  this.mc.interactionManager.clickSlot(this.mc.player.currentScreenHandler.syncId, 47, 1, SlotActionType.QUICK_MOVE, this.mc.player);
                  this.delayCounter = 5;
                  return;
               }

               if (((GenericContainerScreenHandler)fishHook).getRows() == 4) {
                  int b = InventoryUtil.getSlot(net.minecraft.item.Items.AIR);
                  if (b <= 0) {
                     this.mc.player.closeHandledScreen();
                     this.delayCounter = 10;
                     return;
                  }

                  if (this.isSlotProcessed && b == 36) {
                     this.isSlotProcessed = false;
                     this.mc.player.closeHandledScreen();
                     return;
                  }

                  j = this.getSelectedItem();
                  Item item2 = ((ItemStack) this.mc.player.currentScreenHandler.getStacks().get(36)).getItem();
                  if (item2 == net.minecraft.item.Items.AIR) {
                     this.delayCounter = 2;
                     return;
                  }

                  if (item2 == j) {
                     this.mc.interactionManager.clickSlot(this.mc.player.currentScreenHandler.syncId, 36, 1, SlotActionType.QUICK_MOVE, this.mc.player);
                     this.isSlotProcessed = true;
                     this.delayCounter = Math.max(1, this.delay.getIntValue());
                     return;
                  }

                  this.delayCounter = 2;
                  return;
               }

               if (((GenericContainerScreenHandler)fishHook).getRows() == 3) {
                  this.mc.interactionManager.clickSlot(this.mc.player.currentScreenHandler.syncId, 15, 1, SlotActionType.QUICK_MOVE, this.mc.player);
                  this.delayCounter = 10;
                  return;
               }
            }

            this.delayCounter = 20;
         }
      }
   }

   private Item getSelectedItem() {
      Enum<?> a = this.item.getValue();
      int n;
      if (a == AutoSell.Items.ALL) {
         for(n = 0; n < 35; ++n) {
            ItemStack stack = this.mc.player.getInventory().getStack(n);
            if (!stack.isOf(net.minecraft.item.Items.AIR)) {
               return stack.getItem();
            }
         }

         return net.minecraft.item.Items.AIR;
      } else {
         return switch ((Items) a) {
            case SEAPICKLE -> net.minecraft.item.Items.SEA_PICKLE;
            case SWEETBERRIES -> net.minecraft.item.Items.SWEET_BERRIES;
            case BAMBOO -> net.minecraft.item.Items.BAMBOO;
            case PUMPKIN -> net.minecraft.item.Items.PUMPKIN;
            case BONE -> net.minecraft.item.Items.BONE;
            case ALL -> net.minecraft.item.Items.AIR;
         };
      }
   }

   private String getOrderCommand() {
      Item j = this.getSelectedItem();
      return j.equals(net.minecraft.item.Items.BONE) ? "Bones" : j.getName().getString();
   }

   public enum Mode {
      SELL,
      ORDER
   }

   enum Items {
      SEAPICKLE,
      SWEETBERRIES,
      BAMBOO,
      PUMPKIN,
      BONE,
      ALL
   }
}
