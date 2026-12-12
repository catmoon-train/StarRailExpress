package io.wifi.starrailexpress.customcontent;

import io.wifi.starrailexpress.customitem.CustomItemConfig;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customrole.CustomRoleConfig;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class DatapackCustomContentScannerTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void mergesDirectoryAndZipDatapacksWithWorldOverride(@TempDir Path tempDir) throws Exception {
        Path dpDir = tempDir.resolve("datapacks");
        Path folderRoleDir = dpDir.resolve("pack_folder/data/demo/sre_roles");
        Path folderItemDir = dpDir.resolve("pack_folder/data/demo/sre_items");
        Files.createDirectories(folderRoleDir);
        Files.createDirectories(folderItemDir);

        Files.writeString(folderRoleDir.resolve("folder_warden.json"),
                "{\"displayName\":\"Datapack Warden\",\"initialArmor\":2}", StandardCharsets.UTF_8);
        Files.writeString(folderRoleDir.resolve("overridden_role.json"),
                "{\"englishId\":\"overridden_role\",\"displayName\":\"DP Version\"}", StandardCharsets.UTF_8);
        Files.writeString(folderItemDir.resolve("folder_item.json"),
                "{\"displayName\":\"DP Gadget\",\"kind\":\"BASIC\"}", StandardCharsets.UTF_8);

        Path zipFile = dpDir.resolve("pack_zip.zip");
        try (OutputStream os = Files.newOutputStream(zipFile); ZipOutputStream zos = new ZipOutputStream(os, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("data/zipns/sre_roles/zip_ghost.json"));
            zos.write("{\"englishId\":\"zip_ghost\",\"displayName\":\"Zip Ghost\",\"preventDeathCharges\":1}".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("data/zipns/sre_items/zip_blade.json"));
            zos.write("{\"displayName\":\"Zip Blade\",\"kind\":\"VANILLA_WEAPON\"}".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }

        CustomRoleConfig worldRoles = new CustomRoleConfig();
        CustomRoleData worldOverride = new CustomRoleData();
        worldOverride.englishId = "overridden_role";
        worldOverride.displayName = "World Override";
        worldRoles.roles.add(worldOverride);

        CustomRoleConfig mergedRoles = DatapackCustomContentScanner.mergeRoles(
                dpDir, Set.of("pack_folder", "pack_zip.zip"), worldRoles);

        CustomRoleData folderWarden = mergedRoles.findRole("folder_warden");
        assertNotNull(folderWarden);
        assertTrue(folderWarden.sourcePack.startsWith("datapack:pack_folder/"));
        assertEquals(2, folderWarden.initialArmor);

        CustomRoleData zipGhost = mergedRoles.findRole("zip_ghost");
        assertNotNull(zipGhost);
        assertTrue(zipGhost.sourcePack.startsWith("datapack:pack_zip.zip/"));
        assertEquals(1, zipGhost.preventDeathCharges);

        CustomRoleData overridden = mergedRoles.findRole("overridden_role");
        assertNotNull(overridden);
        assertEquals("World Override", overridden.displayName);
        assertEquals("world", overridden.sourcePack);

        CustomItemConfig worldItems = new CustomItemConfig();
        CustomItemConfig mergedItems = DatapackCustomContentScanner.mergeItems(
                dpDir, Set.of("pack_folder", "pack_zip.zip"), worldItems);

        CustomItemData fItem = mergedItems.findItem("folder_item");
        assertNotNull(fItem);
        assertTrue(fItem.sourcePack.startsWith("datapack:pack_folder/"));

        CustomItemData zItem = mergedItems.findItem("zip_blade");
        assertNotNull(zItem);
        assertTrue(zItem.sourcePack.startsWith("datapack:pack_zip.zip/"));
    }
}
