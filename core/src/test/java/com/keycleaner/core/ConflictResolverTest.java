package com.keycleaner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConflictResolverTest {

    @Test
    void vanillaAlwaysWinsOverModCollision() {
        KeybindState state = new KeybindState();
        KeyCombo keyW = KeyCombo.keyboard(87, KeyModifierKind.NONE);
        List<KeyEntry> entries = List.of(
                new KeyEntry("key.mod.dash", "cat.mod", keyW, keyW, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.forward", "key.categories.movement", keyW, keyW, ConflictScope.UNIVERSAL, true)
        );

        var result = ConflictResolver.resolve(entries, state);

        assertEquals(1, result.assignments().size());
        assertEquals("key.mod.dash", result.assignments().get(0).keyId());
        assertNotEquals(keyW, result.assignments().get(0).assigned());
        assertEquals(KeyModifierKind.NONE, result.assignments().get(0).assigned().modifier());
    }

    @Test
    void manualUserEditIsDetectedAndProtected() {
        KeybindState state = new KeybindState();
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        KeyCombo keyJ = KeyCombo.keyboard(74, KeyModifierKind.NONE);

        List<KeyEntry> firstLaunch = List.of(
                new KeyEntry("key.moda.open", "cat.a", keyR, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.modb.open", "cat.b", keyR, keyR, ConflictScope.UNIVERSAL, false)
        );
        var r1 = ConflictResolver.resolve(firstLaunch, state);
        assertEquals(1, r1.assignments().size());
        assertEquals("key.modb.open", r1.assignments().get(0).keyId());
        assertNotEquals(keyJ, r1.assignments().get(0).assigned());

        List<KeyEntry> secondLaunch = List.of(
                new KeyEntry("key.moda.open", "cat.a", keyR, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.modb.open", "cat.b", keyJ, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.modc.open", "cat.c", keyJ, keyJ, ConflictScope.UNIVERSAL, false)
        );
        var r2 = ConflictResolver.resolve(secondLaunch, state);

        assertTrue(state.isUserLocked("key.modb.open"));
        assertEquals(1, r2.assignments().size());
        assertEquals("key.modc.open", r2.assignments().get(0).keyId());
    }

    @Test
    void resetBackToDefaultDoesNotFalselyLockManagedKey() {
        KeybindState state = new KeybindState();
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);

        List<KeyEntry> initial = List.of(
                new KeyEntry("key.moda.open", "cat.a", keyR, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.modb.open", "cat.b", keyR, keyR, ConflictScope.UNIVERSAL, false)
        );
        var r1 = ConflictResolver.resolve(initial, state);
        assertEquals(1, r1.assignments().size());

        // Simulate clicking Reset All: both keys are back at default R.
        var r2 = ConflictResolver.resolve(initial, state);
        assertFalse(state.isUserLocked("key.modb.open"));
        assertEquals(1, r2.assignments().size());
        assertEquals("key.modb.open", r2.assignments().get(0).keyId());
    }

    @Test
    void previouslyInstalledModKeepsKeyWhenNewModIsAdded() {
        KeybindState state = new KeybindState();
        KeyCombo keyK = KeyCombo.keyboard(75, KeyModifierKind.NONE);

        ConflictResolver.resolve(List.of(
                new KeyEntry("key.modz.map", "cat.z", keyK, keyK, ConflictScope.UNIVERSAL, false)
        ), state);

        var result = ConflictResolver.resolve(List.of(
                new KeyEntry("key.moda.skill", "cat.a", keyK, keyK, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.modz.map", "cat.z", keyK, keyK, ConflictScope.UNIVERSAL, false)
        ), state);

        assertEquals(1, result.assignments().size());
        assertEquals("key.moda.skill", result.assignments().get(0).keyId());
    }

    @Test
    void guiAndInGameScopesDoNotConflict() {
        KeybindState state = new KeybindState();
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);

        var result = ConflictResolver.resolve(List.of(
                new KeyEntry("key.jei.recipe", "cat.jei", keyR, keyR, ConflictScope.GUI, false),
                new KeyEntry("key.combat.reload", "cat.combat", keyR, keyR, ConflictScope.IN_GAME, false)
        ), state);

        assertTrue(result.assignments().isEmpty());
    }

    @Test
    void scancodeKeysDoNotCollideWithSameNumericKeysym() {
        KeybindState state = new KeybindState();
        KeyCombo keysym48 = KeyCombo.keyboard(48, KeyModifierKind.NONE);
        KeyCombo scancode48 = KeyCombo.scancode(48, KeyModifierKind.NONE);

        var result = ConflictResolver.resolve(List.of(
                new KeyEntry("key.mod.zero", "cat.a", keysym48, keysym48, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.mod.intl", "cat.b", scancode48, scancode48, ConflictScope.UNIVERSAL, false)
        ), state);

        assertTrue(result.assignments().isEmpty());
        assertEquals(scancode48, KeyCombo.parse(scancode48.serialize()));
    }

    @Test
    void unboundKeysAreLeftUntouched() {
        KeybindState state = new KeybindState();
        var result = ConflictResolver.resolve(List.of(
                new KeyEntry("key.mod.opt1", "cat.mod", KeyCombo.UNBOUND, KeyCombo.UNBOUND, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.mod.opt2", "cat.mod", KeyCombo.UNBOUND, KeyCombo.UNBOUND, ConflictScope.UNIVERSAL, false)
        ), state);

        assertTrue(result.assignments().isEmpty());
    }

    @Test
    void fallsBackToModifierCombosAndAvoidsCtrlCopyPaste() {
        KeybindState state = new KeybindState();
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        List<KeyEntry> entries = new ArrayList<>();
        // 160 collisions forces single keys + ALT + CTRL modifier allocation.
        for (int i = 0; i < 160; i++) {
            String id = String.format("key.mod%03d.action", i);
            entries.add(new KeyEntry(id, "cat.pack", keyR, keyR, ConflictScope.UNIVERSAL, false));
        }

        var result = ConflictResolver.resolve(entries, state);
        assertEquals(159, result.assignments().size());

        boolean usedAlt = result.assignments().stream()
                .anyMatch(a -> a.assigned().modifier() == KeyModifierKind.ALT);
        boolean usedCtrl = result.assignments().stream()
                .anyMatch(a -> a.assigned().modifier() == KeyModifierKind.CTRL);
        assertTrue(usedAlt, "Expected ALT fallback");
        assertTrue(usedCtrl, "Expected CTRL fallback");

        Map<KeyCombo, String> finalMap = new HashMap<>();
        finalMap.put(keyR, "key.mod000.action");
        for (var a : result.assignments()) {
            assertFalse(a.assigned().isUnbound());
            if (a.assigned().modifier() == KeyModifierKind.CTRL) {
                int code = a.assigned().keyCode();
                assertFalse(code == 67 || code == 86 || code == 88 || code == 89 || code == 90,
                        "Should not assign Ctrl+C/V/X/Y/Z: " + a.assigned());
            }
            if (a.assigned().modifier() != KeyModifierKind.NONE) {
                int code = a.assigned().keyCode();
                assertFalse(code == 96 || code == 260 || code == 261,
                        "Should not assign modifier with Grave/Insert/Delete: " + a.assigned());
            }
            assertNull(finalMap.put(a.assigned(), a.keyId()), "Duplicate assigned combo: " + a.assigned());
        }
    }

    @Test
    void disablesModifierFallbackWhenExternalHandlerOwnsModifiers() {
        KeybindState state = new KeybindState();
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        List<KeyEntry> entries = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            entries.add(new KeyEntry(String.format("key.mod%02d", i), "cat.pack", keyR, keyR, ConflictScope.UNIVERSAL, false));
        }

        var result = ConflictResolver.resolve(entries, state, false);
        assertTrue(result.assignments().stream().allMatch(a -> a.assigned().modifier() == KeyModifierKind.NONE));
    }

    @Test
    void deduplicatesDuplicateKeyIdsCleanly() {
        KeybindState state = new KeybindState();
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);

        var result = ConflictResolver.resolve(List.of(
                new KeyEntry("key.dup.same", "cat.a", keyR, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.dup.same", "cat.a", keyR, keyR, ConflictScope.UNIVERSAL, false)
        ), state);

        assertTrue(result.assignments().isEmpty());
    }

    @Test
    void famousModsKeepDefaultKeyOverUnknownNewCollision() {
        KeybindState state = new KeybindState();
        KeyCombo keyM = KeyCombo.keyboard(77, KeyModifierKind.NONE);

        var result = ConflictResolver.resolve(List.of(
                new KeyEntry("key.aaa_smallmod.menu", "cat.aaa", keyM, keyM, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.journeymap.map", "key.categories.journeymap", keyM, keyM, ConflictScope.UNIVERSAL, false)
        ), state);

        assertEquals(1, result.assignments().size());
        assertEquals("key.aaa_smallmod.menu", result.assignments().get(0).keyId());
    }

    @Test
    void famousGuiKeysAreDetectedForFabricScopeFallback() {
        assertTrue(FamousMods.isFamousGuiKey("key.jei.showRecipe"));
        assertTrue(FamousMods.isFamousGuiKey("key.emi.view_recipes"));
        assertFalse(FamousMods.isFamousGuiKey("key.journeymap.map"));
    }

    @Test
    void unbindNonVanillaUnbindsOnlyBoundModKeysAndKeepsVanilla() {
        KeybindState state = new KeybindState();
        KeyCombo keyW = KeyCombo.keyboard(87, KeyModifierKind.NONE);
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        KeyCombo altR = KeyCombo.keyboard(82, KeyModifierKind.ALT);
        state.putManaged("key.mod.alt", altR);

        List<KeyEntry> entries = List.of(
                new KeyEntry("key.forward", "key.categories.movement", keyW, keyW, ConflictScope.UNIVERSAL, true),
                new KeyEntry("key.mod.plain", "cat.mod", keyR, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.mod.alt", "cat.mod", altR, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.mod.already_unbound", "cat.mod", KeyCombo.UNBOUND, KeyCombo.UNBOUND, ConflictScope.UNIVERSAL, false)
        );

        var unbound = ConflictResolver.unbindNonVanilla(entries, state);

        assertEquals(2, unbound.size());
        assertTrue(unbound.stream().allMatch(a -> a.assigned().isUnbound()));
        assertTrue(unbound.stream().noneMatch(a -> a.keyId().equals("key.forward")));
        assertTrue(state.isUserLocked("key.mod.plain"));
        assertTrue(state.isUserLocked("key.mod.alt"));
        assertNull(state.getManaged("key.mod.alt"));

        // Subsequent startup resolve must leave all unbound mod keys unbound.
        List<KeyEntry> afterUnbind = List.of(
                new KeyEntry("key.forward", "key.categories.movement", keyW, keyW, ConflictScope.UNIVERSAL, true),
                new KeyEntry("key.mod.plain", "cat.mod", KeyCombo.UNBOUND, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.mod.alt", "cat.mod", KeyCombo.UNBOUND, keyR, ConflictScope.UNIVERSAL, false)
        );
        assertTrue(ConflictResolver.resolve(afterUnbind, state).assignments().isEmpty());
    }

    @Test
    void statePersistsAtomicallyAndRecoversFromCorruptJson(@TempDir Path tempDir) throws Exception {
        KeybindState state = new KeybindState();
        state.putManaged("key.mod.a", KeyCombo.keyboard(82, KeyModifierKind.ALT));
        state.putManaged("key.mod.s", KeyCombo.scancode(48, KeyModifierKind.NONE));
        state.markUserLocked("key.mod.b");
        state.markSeen("key.mod.a");
        state.save(tempDir);

        assertFalse(Files.exists(tempDir.resolve(KeybindState.FILE_NAME + ".tmp")));

        KeybindState reloaded = KeybindState.load(tempDir);
        assertEquals(KeyCombo.keyboard(82, KeyModifierKind.ALT), reloaded.getManaged("key.mod.a"));
        assertEquals(KeyCombo.scancode(48, KeyModifierKind.NONE), reloaded.getManaged("key.mod.s"));
        assertTrue(reloaded.isUserLocked("key.mod.b"));
        assertTrue(reloaded.isSeen("key.mod.a"));

        Files.writeString(tempDir.resolve(KeybindState.FILE_NAME), "{not-valid-json");
        assertThrows(Exception.class, () -> KeybindState.load(tempDir));
    }

    @Test
    void resetAllAfterUnbindUnlocksAndResolvesConflictsAgain() {
        KeybindState state = new KeybindState();
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        List<KeyEntry> collidingDefaults = List.of(
                new KeyEntry("key.moda.open", "cat.a", keyR, keyR, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.modb.open", "cat.b", keyR, keyR, ConflictScope.UNIVERSAL, false)
        );

        var unbound = ConflictResolver.unbindNonVanilla(collidingDefaults, state);
        assertEquals(2, unbound.size());
        assertTrue(state.isUserLocked("key.moda.open"));
        assertTrue(state.isUserLocked("key.modb.open"));

        // Simulates clicking Reset All on Forge/NeoForge where keys return to defaults without a setKey hook.
        var resolved = ConflictResolver.resolve(collidingDefaults, state);
        assertEquals(1, resolved.assignments().size());
        assertEquals("key.modb.open", resolved.assignments().get(0).keyId());
        assertFalse(state.isUserLocked("key.moda.open"));
        assertFalse(state.isUserLocked("key.modb.open"));
    }

    @Test
    void negativeKeyCodesNormalizeToCanonicalUnbound() {
        KeyCombo negMouse = new KeyCombo(KeyCombo.KeyType.MOUSE, -1, KeyModifierKind.ALT);
        KeyCombo negScan = new KeyCombo(KeyCombo.KeyType.SCANCODE, -5, KeyModifierKind.CTRL);
        assertTrue(negMouse.isUnbound());
        assertTrue(negScan.isUnbound());
        assertEquals(KeyCombo.UNBOUND, negMouse);
        assertEquals(KeyCombo.UNBOUND, negScan);
    }

    @Test
    void modifierParsingIsLocaleIndependent() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(KeyModifierKind.SHIFT, KeyModifierKind.fromName("shift"));
            assertEquals(KeyModifierKind.ALT, KeyModifierKind.fromName("alt"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void createModDetectionAvoidsFalsePositives() {
        assertTrue(FamousMods.isFamousModKey("key.create.rotate", "key.categories.create"));
        assertTrue(FamousMods.isFamousModKey("key.create.toolmenu", "cat.other"));
        assertFalse(FamousMods.isFamousModKey("key.somemod.create_waypoint", "cat.somemod"));
    }

    @Test
    void profileKeyNormalizesServerAddressesLanAndWorlds() {
        assertEquals("server:play.example.com",
                ProfileKey.forServer("Play.Example.COM:25565", false, "My Server"));
        assertEquals("server:play.example.com",
                ProfileKey.forServer("play.example.com.", false, null));
        assertEquals("server:127.0.0.1",
                ProfileKey.forServer("/127.0.0.1:25565", false, null));
        assertEquals("server:play.example.com:25566",
                ProfileKey.forServer("play.example.com:25566", false, null));
        assertEquals("server:[2001:db8::1]",
                ProfileKey.forServer("[2001:DB8::1]:25565", false, null));
        assertEquals("server:[2001:db8::1]:25570",
                ProfileKey.forServer("[2001:db8::1]:25570", false, null));
        assertEquals("lan:alex's world",
                ProfileKey.forServer("192.168.1.9:51423", true, "  Alex's   World "));
        assertEquals("world:my modded survival",
                ProfileKey.forWorld("  My  Modded Survival "));
        assertEquals(ProfileKey.GLOBAL, ProfileKey.forServer("", false, null));
    }

    @Test
    void cleanedKeysPersistAcrossLeaveQuitResetAndRejoinByServerAddress(@TempDir Path tempDir) {
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        KeyCombo keyW = KeyCombo.keyboard(87, KeyModifierKind.NONE);
        FakePlatform platform = new FakePlatform(tempDir);
        platform.register("key.forward", "key.categories.movement", keyW, true);
        platform.register("key.moda.open", "cat.a", keyR, false);
        platform.register("key.modb.open", "cat.b", keyR, false);

        // 1. Startup cleans colliding key.modb.open -> G.
        KeyCleanerService.runOnStartup(platform);
        KeyCombo cleanedB = platform.getCurrent("key.modb.open");
        assertNotEquals(keyR, cleanedB);

        // 2. Join server with explicit :25565 port.
        String serverJoin1 = ProfileKey.forServer("Play.MyServer.NET:25565", false, "MyServer");
        KeyCleanerService.onEnterProfile(platform, serverJoin1);
        assertEquals(cleanedB, platform.getCurrent("key.modb.open"));

        // 3. Simulate a mod/client resetting keybinds back to defaults during disconnect.
        platform.resetAllToDefaults();
        assertEquals(keyR, platform.getCurrent("key.modb.open"));

        // Leaving restores the saved profile instead of overwriting it with reset defaults.
        int restoredOnLeave = KeyCleanerService.onLeaveProfile(platform, serverJoin1);
        assertEquals(1, restoredOnLeave);
        assertEquals(cleanedB, platform.getCurrent("key.modb.open"));

        // 4. Simulate quitting the game and losing options.txt completely before relaunching.
        platform.resetAllToDefaults();
        KeyCleanerService.runOnStartup(platform);
        assertEquals(cleanedB, platform.getCurrent("key.modb.open"));

        // 5. Rejoin the same server without port (different casing/format -> same normalized key).
        platform.resetAllToDefaults();
        String serverJoin2 = ProfileKey.forServer("play.myserver.net", false, "MyServer");
        assertEquals(serverJoin1, serverJoin2);
        int restoredOnRejoin = KeyCleanerService.onEnterProfile(platform, serverJoin2);
        assertEquals(1, restoredOnRejoin);
        assertEquals(cleanedB, platform.getCurrent("key.modb.open"));
    }

    @Test
    void separateServersAndWorldsMaintainDistinctSavedProfiles(@TempDir Path tempDir) {
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        KeyCombo keyW = KeyCombo.keyboard(87, KeyModifierKind.NONE);
        KeyCombo keyJ = KeyCombo.keyboard(74, KeyModifierKind.NONE);
        FakePlatform platform = new FakePlatform(tempDir);
        platform.register("key.forward", "key.categories.movement", keyW, true);
        platform.register("key.moda.open", "cat.a", keyR, false);
        platform.register("key.modb.open", "cat.b", keyR, false);

        KeyCleanerService.runOnStartup(platform);
        KeyCombo globalB = platform.getCurrent("key.modb.open");

        // Server A: unbind all non-vanilla keys.
        String serverA = ProfileKey.forServer("pvp.example.com", false, null);
        KeyCleanerService.onEnterProfile(platform, serverA);
        assertEquals(2, KeyCleanerService.unbindNonVanilla(platform, serverA));
        KeyCleanerService.onLeaveProfile(platform, serverA);

        // Server B (first visit): inherits clean global profile, not Server A's unbound keys.
        String serverB = ProfileKey.forServer("smp.example.com:25566", false, null);
        KeyCleanerService.onEnterProfile(platform, serverB);
        assertEquals(keyR, platform.getCurrent("key.moda.open"));
        assertEquals(globalB, platform.getCurrent("key.modb.open"));

        // Manual edit on Server B saved when closing Key Binds screen.
        platform.setCurrent("key.modb.open", keyJ);
        KeyCleanerService.syncCurrentProfile(platform, serverB);
        KeyCleanerService.onLeaveProfile(platform, serverB);

        // Singleplayer world also gets global baseline cleanly.
        String world = ProfileKey.forWorld("My Survival");
        KeyCleanerService.onEnterProfile(platform, world);
        assertEquals(globalB, platform.getCurrent("key.modb.open"));
        KeyCleanerService.onLeaveProfile(platform, world);

        // Rejoin Server A -> restores UNBOUND; rejoin Server B -> restores manual key J.
        KeyCleanerService.onEnterProfile(platform, serverA);
        assertTrue(platform.getCurrent("key.moda.open").isUnbound());
        assertTrue(platform.getCurrent("key.modb.open").isUnbound());
        assertEquals(keyW, platform.getCurrent("key.forward"));
        KeyCleanerService.onLeaveProfile(platform, serverA);

        KeyCleanerService.onEnterProfile(platform, serverB);
        assertEquals(keyR, platform.getCurrent("key.moda.open"));
        assertEquals(keyJ, platform.getCurrent("key.modb.open"));
    }

    @Test
    void upgradesLegacyStateWithoutSavedProfilesAndRestoresManagedKeys(@TempDir Path tempDir) throws Exception {
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        KeyCombo altR = KeyCombo.keyboard(82, KeyModifierKind.ALT);
        Files.writeString(tempDir.resolve(KeybindState.FILE_NAME), """
                {
                  "autoResolveOnStartup": true,
                  "managedBindings": {
                    "key.modb.open": "K:82:ALT"
                  },
                  "userLockedKeys": [],
                  "seenKeys": ["key.moda.open", "key.modb.open"]
                }
                """);

        FakePlatform platform = new FakePlatform(tempDir);
        platform.register("key.moda.open", "cat.a", keyR, false);
        platform.register("key.modb.open", "cat.b", keyR, false);

        KeyCleanerService.runOnStartup(platform);
        assertEquals(altR, platform.getCurrent("key.modb.open"));
    }

    private static final class FakePlatform implements KeybindPlatform {
        private final Path configDir;
        private final Map<String, KeyEntry> entries = new LinkedHashMap<>();

        FakePlatform(Path configDir) {
            this.configDir = configDir;
        }

        void register(String id, String category, KeyCombo defaultCombo, boolean vanilla) {
            entries.put(id, new KeyEntry(id, category, defaultCombo, defaultCombo, ConflictScope.UNIVERSAL, vanilla));
        }

        KeyCombo getCurrent(String id) {
            return entries.get(id).current();
        }

        void setCurrent(String id, KeyCombo combo) {
            KeyEntry e = entries.get(id);
            entries.put(id, new KeyEntry(e.id(), e.category(), combo, e.defaultCombo(), e.scope(), e.vanilla()));
        }

        void resetAllToDefaults() {
            for (String id : new ArrayList<>(entries.keySet())) {
                KeyEntry e = entries.get(id);
                entries.put(id, new KeyEntry(e.id(), e.category(), e.defaultCombo(), e.defaultCombo(), e.scope(), e.vanilla()));
            }
        }

        @Override
        public List<KeyEntry> readAllBindings() {
            return new ArrayList<>(entries.values());
        }

        @Override
        public void applyAssignments(List<ConflictResolver.Assignment> assignments) {
            for (var a : assignments) {
                if (entries.containsKey(a.keyId())) {
                    setCurrent(a.keyId(), a.assigned());
                }
            }
        }

        @Override
        public Path getConfigDir() {
            return configDir;
        }

        @Override
        public void logInfo(String message) {}

        @Override
        public void logWarn(String message, Throwable error) {}
    }
}
