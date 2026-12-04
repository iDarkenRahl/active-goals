package com.activegoals;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;
import net.runelite.client.plugins.PluginDescriptor;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ActiveGoalsVersionTest
{
    @Test
    void pluginMetadataAndSidebarVersionUseTheSameReleaseVersion() throws Exception
    {
        Properties hubMetadata = new Properties();
        try (InputStream input = Files.newInputStream(Paths.get("runelite-plugin.properties")))
        {
            hubMetadata.load(input);
        }
        Properties packagedMetadata = new Properties();
        try (InputStream input = getClass().getResourceAsStream("/runelite-plugin.properties"))
        {
            assertNotNull(input, "Plugin metadata must be packaged as a resource");
            packagedMetadata.load(input);
        }

        String version = hubMetadata.getProperty("version");
        assertNotNull(version, "Plugin Hub metadata must declare a version");
        assertTrue(version.matches("(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)"),
            "Release version must use MAJOR.MINOR.PATCH");
        assertEquals(version, packagedMetadata.getProperty("version"));
        assertEquals(version, ActiveGoalsConfig.VERSION);
        String tags = hubMetadata.getProperty("tags");
        assertNotNull(tags, "Plugin Hub metadata must declare tags");
        assertEquals(tags, packagedMetadata.getProperty("tags"));
        assertArrayEquals(tags.split(","), ActiveGoalsPlugin.class.getAnnotation(PluginDescriptor.class).tags());

    }
}
