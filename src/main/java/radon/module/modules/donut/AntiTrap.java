package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.EntitySpawnEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;

import java.util.ArrayList;
import java.util.List;

public final class AntiTrap extends Module {
    public AntiTrap() {
        super(EncryptedString.of("Anti Trap"), EncryptedString.of("Helps you escape traps"), -1, Category.DONUT);
        this.addSettings();
    }

    @Override
    public void onEnable() {
        this.removeTrapEntities();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        super.onDisable();
    }

    @EventListener
    public void onTick(TickEvent event) {
        this.removeTrapEntities();
    }

    @EventListener
    public void onEntitySpawn(EntitySpawnEvent entitySpawnEvent) {
        if (this.isTrapEntity(entitySpawnEvent.packet.getEntityType())) {
            entitySpawnEvent.cancel();
        }
    }

    private void removeTrapEntities() {
        if (this.mc.world == null) {
            return;
        }

        List<Entity> trapEntities = new ArrayList<>();
        this.mc.world.getEntities().forEach(entity -> {
            if (entity != null && this.isTrapEntity(entity.getType())) {
                trapEntities.add(entity);
            }
        });

        trapEntities.forEach(trapEntity -> {
            if (!trapEntity.isRemoved()) {
                trapEntity.remove(Entity.RemovalReason.DISCARDED);
            }
        });
    }

    private boolean isTrapEntity(EntityType<?> entityType) {
        return entityType != null && (entityType.equals(EntityType.ARMOR_STAND) ||
                entityType.equals(EntityType.CHEST_MINECART) ||
                entityType.equals(EntityType.MINECART) ||
                entityType.equals(EntityType.HOPPER_MINECART));
    }
}
