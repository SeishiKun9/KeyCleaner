package com.keycleaner.forge121;

import com.keycleaner.core.ConflictResolver;
import com.keycleaner.core.ConflictScope;
import com.keycleaner.core.KeyCleanerService;
import com.keycleaner.core.KeyCombo;
import com.keycleaner.core.KeyEntry;
import com.keycleaner.core.KeyModifierKind;
import com.keycleaner.core.KeybindPlatform;
import com.keycleaner.core.ProfileKey;
import com.keycleaner.core.VanillaKeys;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.ref.WeakReference;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class KeyCleanerForgeClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("KeyCleaner");
    private static final AtomicBoolean STARTUP_DONE = new AtomicBoolean(false);
    private static final KeybindPlatform PLATFORM = new ForgePlatform();
    private static Component pendingButtonLabel = null;
    private static WeakReference<Screen> lastParentScreen = new WeakReference<>(null);
    private static WeakReference<Button> activeCleanButton = new WeakReference<>(null);
    private static String activeProfileId = ProfileKey.GLOBAL;
    private static boolean inWorld = false;
    private static boolean wasOnKeyBindsScreen = false;

    private KeyCleanerForgeClient() {}

    public static void register() {
        MinecraftForge.EVENT_BUS.addListener(KeyCleanerForgeClient::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(KeyCleanerForgeClient::onScreenInit);
        MinecraftForge.EVENT_BUS.addListener(KeyCleanerForgeClient::onScreenRender);
        MinecraftForge.EVENT_BUS.addListener(KeyCleanerForgeClient::onRegisterClientCommands);
        LOGGER.info("[KeyCleaner] Loaded (Forge 1.21.1)");
    }

    private static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("keycleaner")
                        .then(Commands.literal("unbind").executes(ctx -> {
                            int count = KeyCleanerService.unbindNonVanilla(PLATFORM, activeProfileId);
                            Component msg = count > 0
                                    ? Component.translatable("keycleaner.command.unbound", count)
                                    : Component.translatable("keycleaner.command.already_unbound");
                            ctx.getSource().sendSuccess(() -> msg, false);
                            return Command.SINGLE_SUCCESS;
                        }))
        );
    }

    private static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options == null || mc.options.keyMappings == null) {
            return;
        }
        if (STARTUP_DONE.compareAndSet(false, true)) {
            KeyCleanerService.runOnStartup(PLATFORM);
        }
        handleTickTransitions(mc);
    }

    private static void handleTickTransitions(Minecraft mc) {
        boolean nowOnKeyBinds = mc.screen instanceof KeyBindsScreen;
        if (wasOnKeyBindsScreen && !nowOnKeyBinds) {
            KeyCleanerService.syncCurrentProfile(PLATFORM, activeProfileId);
        }
        wasOnKeyBindsScreen = nowOnKeyBinds;

        boolean nowInWorld = mc.level != null;
        if (nowInWorld) {
            String targetProfile = resolveCurrentProfileId(mc);
            if (!inWorld) {
                activeProfileId = targetProfile;
                inWorld = true;
                KeyCleanerService.onEnterProfile(PLATFORM, targetProfile);
            } else if (!targetProfile.equals(activeProfileId)) {
                KeyCleanerService.onLeaveProfile(PLATFORM, activeProfileId);
                activeProfileId = targetProfile;
                KeyCleanerService.onEnterProfile(PLATFORM, targetProfile);
            }
        } else if (inWorld) {
            KeyCleanerService.onLeaveProfile(PLATFORM, activeProfileId);
            inWorld = false;
            activeProfileId = ProfileKey.GLOBAL;
        }
    }

    private static String resolveCurrentProfileId(Minecraft mc) {
        if (mc.level == null) {
            return ProfileKey.GLOBAL;
        }
        IntegratedServer singleplayer = mc.getSingleplayerServer();
        if (singleplayer != null) {
            Path root = singleplayer.getWorldPath(LevelResource.ROOT).normalize();
            Path folder = root.getFileName();
            String worldId = folder != null ? folder.toString() : singleplayer.getWorldData().getLevelName();
            return ProfileKey.forWorld(worldId);
        }
        ServerData server = mc.getCurrentServer();
        if (server != null) {
            return ProfileKey.forServer(server.ip, server.type() == ServerData.Type.LAN, server.name);
        }
        ClientPacketListener connection = mc.getConnection();
        if (connection != null) {
            SocketAddress remote = connection.getConnection().getRemoteAddress();
            if (remote instanceof InetSocketAddress inet) {
                return ProfileKey.forServer(inet.getHostString() + ":" + inet.getPort(), false, null);
            }
            if (remote != null) {
                return ProfileKey.forServer(remote.toString(), false, null);
            }
        }
        return ProfileKey.GLOBAL;
    }

    private static void onScreenInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof KeyBindsScreen screen)) {
            lastParentScreen = new WeakReference<>(event.getScreen());
            activeCleanButton = new WeakReference<>(null);
            pendingButtonLabel = null;
            return;
        }
        Component label = pendingButtonLabel != null
                ? pendingButtonLabel
                : Component.translatable("keycleaner.button.clean");
        pendingButtonLabel = null;

        Button cleanButton = Button.builder(label, btn -> {
            var result = KeyCleanerService.runManually(PLATFORM, activeProfileId);
            int count = result.assignments().size();
            Component feedback = count > 0
                    ? Component.translatable("keycleaner.button.cleaned", count)
                    : Component.translatable("keycleaner.button.no_conflicts");
            Minecraft mc = Minecraft.getInstance();
            Screen parent = lastParentScreen.get();
            if (screen.getClass() == KeyBindsScreen.class && parent != null) {
                pendingButtonLabel = feedback;
                mc.setScreen(new KeyBindsScreen(parent, mc.options));
            } else {
                pendingButtonLabel = feedback;
                btn.setMessage(feedback);
                screen.resize(mc, screen.width, screen.height);
                pendingButtonLabel = null;
            }
        }).bounds(screen.width - 110, 6, 104, 20).build();

        activeCleanButton = new WeakReference<>(cleanButton);
        event.addListener(cleanButton);
    }

    private static void onScreenRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen() instanceof KeyBindsScreen screen) {
            Button btn = activeCleanButton.get();
            int expectedX = screen.width - 110;
            if (btn != null && btn.getX() != expectedX) {
                btn.setX(expectedX);
            }
        }
    }

    private static KeyModifierKind fromForgeModifier(KeyModifier modifier) {
        if (modifier == null) return KeyModifierKind.NONE;
        return switch (modifier) {
            case ALT -> KeyModifierKind.ALT;
            case CONTROL -> KeyModifierKind.CTRL;
            case SHIFT -> KeyModifierKind.SHIFT;
            case NONE -> KeyModifierKind.NONE;
        };
    }

    private static KeyModifier toForgeModifier(KeyModifierKind kind) {
        if (kind == null) return KeyModifier.NONE;
        return switch (kind) {
            case ALT -> KeyModifier.ALT;
            case CTRL -> KeyModifier.CONTROL;
            case SHIFT -> KeyModifier.SHIFT;
            case NONE -> KeyModifier.NONE;
        };
    }

    private static ConflictScope fromConflictContext(IKeyConflictContext context) {
        if (context == KeyConflictContext.GUI) return ConflictScope.GUI;
        if (context == KeyConflictContext.IN_GAME) return ConflictScope.IN_GAME;
        return ConflictScope.UNIVERSAL;
    }

    private static KeyCombo toCombo(InputConstants.Key key, KeyModifier modifier) {
        if (key == null || key.equals(InputConstants.UNKNOWN)) {
            return KeyCombo.UNBOUND;
        }
        KeyModifierKind mod = fromForgeModifier(modifier);
        return switch (key.getType()) {
            case MOUSE -> KeyCombo.mouse(key.getValue(), mod);
            case SCANCODE -> KeyCombo.scancode(key.getValue(), mod);
            case KEYSYM -> KeyCombo.keyboard(key.getValue(), mod);
        };
    }

    private static InputConstants.Key toInputKey(KeyCombo combo) {
        if (combo == null || combo.isUnbound()) {
            return InputConstants.UNKNOWN;
        }
        return switch (combo.type()) {
            case MOUSE -> InputConstants.Type.MOUSE.getOrCreate(combo.keyCode());
            case SCANCODE -> InputConstants.Type.SCANCODE.getOrCreate(combo.keyCode());
            case KEYSYM -> InputConstants.Type.KEYSYM.getOrCreate(combo.keyCode());
        };
    }

    private static final class ForgePlatform implements KeybindPlatform {
        @Override
        public List<KeyEntry> readAllBindings() {
            Minecraft mc = Minecraft.getInstance();
            KeyMapping[] mappings = mc.options.keyMappings;
            List<KeyEntry> entries = new ArrayList<>(mappings.length);
            for (KeyMapping mapping : mappings) {
                entries.add(new KeyEntry(
                        mapping.getName(),
                        mapping.getCategory(),
                        toCombo(mapping.getKey(), mapping.getKeyModifier()),
                        toCombo(mapping.getDefaultKey(), mapping.getDefaultKeyModifier()),
                        fromConflictContext(mapping.getKeyConflictContext()),
                        VanillaKeys.isVanilla(mapping.getName())
                ));
            }
            return entries;
        }

        @Override
        public void applyAssignments(List<ConflictResolver.Assignment> assignments) {
            Minecraft mc = Minecraft.getInstance();
            Map<String, KeyCombo> targetById = new HashMap<>(assignments.size());
            for (ConflictResolver.Assignment assignment : assignments) {
                targetById.put(assignment.keyId(), assignment.assigned());
            }
            for (KeyMapping mapping : mc.options.keyMappings) {
                KeyCombo target = targetById.get(mapping.getName());
                if (target == null) {
                    continue;
                }
                mapping.setKeyModifierAndCode(toForgeModifier(target.modifier()), toInputKey(target));
            }
            KeyMapping.resetMapping();
            mc.options.save();
        }

        @Override
        public void saveOptions() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options != null) {
                mc.options.save();
            }
        }

        @Override
        public Path getConfigDir() {
            return FMLPaths.CONFIGDIR.get();
        }

        @Override
        public void logInfo(String message) {
            LOGGER.info(message);
        }

        @Override
        public void logWarn(String message, Throwable error) {
            LOGGER.warn(message, error);
        }
    }
}
