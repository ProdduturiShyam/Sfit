package com.sfit.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Comparator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class UserUploadStorage {

    private final Path uploadRoot;

    public UserUploadStorage(@Value("${app.upload.dir:uploads}") String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    public Path prepareUserDirectory(String userId) {
        Path userDirectory = getUserDirectory(userId);
        try {
            Files.createDirectories(userDirectory);
            if (Files.isSymbolicLink(userDirectory)) {
                throw new IllegalStateException("User upload directory must not be a symbolic link.");
            }
            return userDirectory;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to prepare user upload directory.", e);
        }
    }

    public String getUserDirectoryName(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("User ID is required for upload storage.");
        }
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(userId.getBytes(StandardCharsets.UTF_8));
    }

    public void deleteUserFiles(String userId) {
        Path userDirectory = getUserDirectory(userId);
        if (!Files.exists(userDirectory, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }

        try (var paths = Files.walk(userDirectory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to remove user-uploaded files.", e);
        }
    }

    private Path getUserDirectory(String userId) {
        Path userDirectory = uploadRoot.resolve(getUserDirectoryName(userId)).normalize();
        if (!userDirectory.startsWith(uploadRoot)) {
            throw new IllegalArgumentException("Invalid user upload directory.");
        }
        return userDirectory;
    }
}
