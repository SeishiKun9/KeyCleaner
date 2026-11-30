package com.keycleaner.core;

import java.nio.file.Path;
import java.util.List;

public interface KeybindPlatform {
    List<KeyEntry> readAllBindings();

    void applyAssignments(List<ConflictResolver.Assignment> assignments);

    Path getConfigDir();

    void logInfo(String message);

    void logWarn(String message, Throwable error);
}
