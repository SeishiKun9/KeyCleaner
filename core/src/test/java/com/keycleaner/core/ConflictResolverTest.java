package com.keycleaner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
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
}
