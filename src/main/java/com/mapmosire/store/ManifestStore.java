package com.mapmosire.store;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.mapmosire.model.MapProject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads and writes manifest.json files using Jackson. */
public final class ManifestStore {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    private ManifestStore() {}

    /** Load a MapProject from a manifest.json file. */
    public static MapProject load(Path manifestPath) throws IOException {
        String json = Files.readString(manifestPath);
        return MAPPER.readValue(json, MapProject.class);
    }

    /** Save a MapProject to a manifest.json file. */
    public static void save(MapProject project, Path manifestPath) throws IOException {
        String json = MAPPER.writeValueAsString(project);
        Files.createDirectories(manifestPath.getParent());
        Files.writeString(manifestPath, json);
    }
}
