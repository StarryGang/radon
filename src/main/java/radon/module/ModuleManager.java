package radon.module;

import radon.Radon;
import radon.event.EventListener;
import radon.event.events.KeyEvent;
import radon.gui.ClickGUI;
import radon.module.modules.combat.AnchorMacro;
import radon.module.modules.combat.AutoCrystal;
import radon.module.modules.combat.AutoInventoryTotem;
import radon.module.modules.combat.AutoTotem;
import radon.module.modules.combat.DoubleAnchor;
import radon.module.modules.combat.ElytraSwap;
import radon.module.modules.combat.Hitbox;
import radon.module.modules.combat.HoverTotem;
import radon.module.modules.combat.MaceSwap;
import radon.module.modules.combat.ShieldBreaker;
import radon.module.modules.combat.StaticHitboxes;
import radon.module.modules.combat.Triggerbot;
import radon.module.modules.client.HudEditorModule;
import radon.module.modules.client.HudModule;
import radon.module.modules.client.ThemeModule;
import radon.module.modules.donut.AntiTrap;
import radon.module.modules.donut.AutoSpawnerSell;
import radon.module.modules.donut.AutoSell;
import radon.module.modules.donut.AutoTPA;
import radon.module.modules.donut.BoneDropper;
import radon.module.modules.donut.ChunkFinder;
import radon.module.modules.donut.CoordSnapper;
import radon.module.modules.donut.FakeStats;
import radon.module.modules.donut.GrowthFinder;
import radon.module.modules.donut.HomeReset;
import radon.module.modules.donut.HomeSetter;
import radon.module.modules.donut.HideScoreboard;
import radon.module.modules.donut.KeyPearl;
import radon.module.modules.donut.NoBlockInteract;
import radon.module.modules.donut.RainNotifier;
import radon.module.modules.donut.ShulkerDropper;
import radon.module.modules.donut.SpawnerProtect;
import radon.module.modules.donut.StashFinder;
import radon.module.modules.donut.SusChunkFinder;
import radon.module.modules.donut.TabDetector;
import radon.module.modules.donut.TpaMacro;
import radon.module.modules.donut.TpaAllMacro;
import radon.module.modules.misc.AntiAfk;
import radon.module.modules.misc.AutoEat;
import radon.module.modules.misc.AutoFirework;
import radon.module.modules.misc.AutoLog;
import radon.module.modules.misc.AutoMine;
import radon.module.modules.misc.AutoRespawn;
import radon.module.modules.misc.AutoTool;
import radon.module.modules.misc.ChestStealer;
import radon.module.modules.misc.ElytraGlide;
import radon.module.modules.misc.FastPlace;
import radon.module.modules.misc.FreecamMining;
import radon.module.modules.misc.NameProtect;
import radon.module.modules.misc.PlayerDetector;
import radon.module.modules.misc.Sprint;
import radon.module.modules.render.AmethystClusterESP;
import radon.module.modules.render.Freecam;
import radon.module.modules.render.FullBright;
import radon.module.modules.render.HoleESP;
import radon.module.modules.render.LightESP;
import radon.module.modules.render.MobESP;
import radon.module.modules.render.PlayerESP;
import radon.module.modules.render.SpawnerNotifier;
import radon.module.modules.render.StorageESP;
import radon.module.modules.render.SusESP;
import radon.module.modules.render.Tracers;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

public final class ModuleManager {
    private final List<Module> modules = new ArrayList<>();
    private final LinkedHashMap<String, List<Module>> categories = new LinkedHashMap<>();

    public ModuleManager() {
        registerCategory(Category.COMBAT,
                new AutoTotem(),
                new AutoInventoryTotem(),
                new HoverTotem(),
                new AnchorMacro(),
                new ShieldBreaker(),
                new Triggerbot(),
                new AutoCrystal(),
                new Hitbox(),
                new StaticHitboxes(),
                new ElytraSwap(),
                new DoubleAnchor(),
                new MaceSwap());

        registerCategory(Category.DONUT,
                new AntiTrap(),
                new NoBlockInteract(),
                new HideScoreboard(),
                new BoneDropper(),
                new GrowthFinder(),
                new SusChunkFinder(),
                new ChunkFinder(),
                new KeyPearl(),
                new AutoTPA(),
                new TpaMacro(),
                new TpaAllMacro(),
                new HomeSetter(),
                new HomeReset(),
                new CoordSnapper(),
                new TabDetector(),
                new RainNotifier(),
                new SpawnerProtect(),
                new StashFinder(),
                new AutoSpawnerSell(),
                new AutoSell(),
                new ShulkerDropper(),
                new PlayerDetector(),
                new FakeStats());

        registerCategory(Category.RENDER,
                new FullBright(),
                new Freecam(),
                new PlayerESP(),
                new Tracers(),
                new StorageESP(),
                new HoleESP(),
                new LightESP(),
                new MobESP(),
                new AmethystClusterESP(),
                new SpawnerNotifier(),
                new SusESP());

        registerCategory(Category.MISC,
                new Sprint(),
                new FastPlace(),
                new AutoTool(),
                new NameProtect(),
                new AutoEat(),
                new AutoLog(),
                new AutoMine(),
                new AutoRespawn(),
                new AntiAfk(),
                new ChestStealer(),
                new FreecamMining(),
                new ElytraGlide(),
                new AutoFirework());

        registerCategory(Category.CLIENT,
                new Module("ClickGUI", "Opens the Radon ClickGUI.", GLFW.GLFW_KEY_RIGHT_SHIFT, Category.CLIENT, true, true),
                new ThemeModule(),
                new HudModule(),
                new HudEditorModule());
    }

    public void tick() {
        if (!Radon.hasRuntimeAccess()) {
            return;
        }

        for (Module module : modules) {
            if (module.isEnabled()) {
                module.tick();
            }
        }
    }

    @EventListener
    public void onKey(KeyEvent event) {
        if (Radon.mc == null || event.mode != GLFW.GLFW_PRESS) {
            return;
        }

        if (Radon.mc.currentScreen instanceof ChatScreen) {
            return;
        }

        boolean runtimeAuthorized = Radon.hasRuntimeAccess();
        for (Module module : modules) {
            if (!module.isBoundTo(event.key)) {
                continue;
            }

            if ("ClickGUI".equalsIgnoreCase(module.getName())) {
                if (runtimeAuthorized) {
                    toggleClickGui();
                    event.cancel();
                }
                return;
            }

            if (!runtimeAuthorized) {
                return;
            }

            if (Radon.mc.player != null) {
                module.toggle();
                event.cancel();
                return;
            }
        }
    }

    public void toggleClickGui() {
        if (Radon.mc == null) {
            return;
        }

        Screen screen = Radon.mc.currentScreen;
        if (screen instanceof ClickGUI clickGUI) {
            clickGUI.requestClose();
            return;
        }

        Radon.mc.setScreen(new ClickGUI());
    }

    public LinkedHashMap<String, List<Module>> getCategories() {
        return categories;
    }

    public List<Module> getModules() {
        return modules;
    }

    public Module getModule(String name) {
        for (Module module : modules) {
            if (module.getName().equalsIgnoreCase(name)) {
                return module;
            }
        }

        return null;
    }

    public Module getModuleByClass(Class<? extends Module> type) {
        Objects.requireNonNull(type);
        for (Module module : modules) {
            if (type.isInstance(module)) {
                return module;
            }
        }

        return null;
    }

    public void disableAllForAuthLockdown() {
        for (Module module : modules) {
            if (!module.isLocked() && module.isEnabled()) {
                module.setEnabled(false);
            }
        }
    }

    private void registerCategory(Category category, Module... categoryModules) {
        List<Module> ordered = new ArrayList<>();
        for (Module module : categoryModules) {
            ordered.add(module);
            modules.add(module);
            if (Radon.INSTANCE != null && Radon.INSTANCE.getEventBus() != null) {
                Radon.INSTANCE.getEventBus().register(module);
            }
        }
        categories.put(category.getDisplayName(), ordered);
    }

}
