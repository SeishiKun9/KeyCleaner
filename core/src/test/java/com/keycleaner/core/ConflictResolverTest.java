package com.keycleaner.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
    void unboundKeysAreLeftUntouched() {
        KeybindState state = new KeybindState();
        var result = ConflictResolver.resolve(List.of(
                new KeyEntry("key.mod.opt1", "cat.mod", KeyCombo.UNBOUND, KeyCombo.UNBOUND, ConflictScope.UNIVERSAL, false),
                new KeyEntry("key.mod.opt2", "cat.mod", KeyCombo.UNBOUND, KeyCombo.UNBOUND, ConflictScope.UNIVERSAL, false)
        ), state);

        assertTrue(result.assignments().isEmpty());
    }

    @Test
    void fallsBackToModifierCombosWhenSingleKeysExhausted() {
        KeybindState state = new KeybindState();
        KeyCombo keyR = KeyCombo.keyboard(82, KeyModifierKind.NONE);
        List<KeyEntry> entries = new ArrayList<>();
        for (int i = 0; i < 80; i++) {
            String id = String.format("key.mod%02d.action", i);
            entries.add(new KeyEntry(id, "cat.pack", keyR, keyR, ConflictScope.UNIVERSAL, false));
        }

        var result = ConflictResolver.resolve(entries, state);
        assertEquals(79, result.assignments().size());

        boolean usedAltModifier = result.assignments().stream()
                .anyMatch(a -> a.assigned().modifier() == KeyModifierKind.ALT);
        assertTrue(usedAltModifier, "Expected modifier fallback once single keys are exhausted");

        Map<KeyCombo, String> finalMap = new HashMap<>();
        finalMap.put(keyR, "key.mod00.action");
        for (var a : result.assignments()) {
            assertFalse(a.assigned().isUnbound());
            assertNull(finalMap.put(a.assigned(), a.keyId()), "Duplicate assigned combo: " + a.assigned());
        }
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
    void statePersistsAndRecoversFromCorruptJson(@TempDir Path tempDir) throws Exception {
        KeybindState state = new KeybindState();
        state.putManaged("key.mod.a", KeyCombo.keyboard(82, KeyModifierKind.ALT));
        state.markUserLocked("key.mod.b");
        state.markSeen("key.mod.a");
        state.save(tempDir);

        KeybindState reloaded = KeybindState.load(tempDir);
        assertEquals(KeyCombo.keyboard(82, KeyModifierKind.ALT), reloaded.getManaged("key.mod.a"));
        assertTrue(reloaded.isUserLocked("key.mod.b"));
        assertTrue(reloaded.isSeen("key.mod.a"));

        Files.writeString(tempDir.resolve(KeybindState.FILE_NAME), "{not-valid-json");
        assertThrows(Exception.class, () -> KeybindState.load(tempDir));
    }
}
