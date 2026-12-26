package io.wifi.starrailexpress.client.media;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class WebView2SmokeTest {
    @Test
    void initializesNavigatesUpdatesBoundsAndShutsDown(@TempDir(cleanup = CleanupMode.NEVER) Path tempDir) throws Exception {
        Assumptions.assumeTrue(WebView2Host.isSupported(), "System WebView2 runtime not available");

        WebView2Host.setUserDataFolderForTest(tempDir);
        WinDef.HWND owner = User32.INSTANCE.CreateWindowEx(
                0,
                "STATIC",
                "SRE_WV2_Test_Owner",
                WinUser.WS_OVERLAPPEDWINDOW,
                0, 0, 320, 240,
                null, null,
                Kernel32.INSTANCE.GetModuleHandle(null),
                null);
        assertNotNull(owner, "Failed to create test owner HWND");
        long ownerHandle = Pointer.nativeValue(owner.getPointer());
        try {
            WebView2Host.showUrl(ownerHandle, "about:blank", 0, 0, 320, 240, () -> {});
            long deadline = System.currentTimeMillis() + 15_000L;
            WebView2Host.Status status = WebView2Host.status();
            while (System.currentTimeMillis() < deadline
                    && (status.state() == WebView2Host.State.IDLE || status.state() == WebView2Host.State.INITIALIZING)) {
                Thread.sleep(100L);
                status = WebView2Host.status();
            }
            assertEquals(WebView2Host.State.READY, status.state(), "WebView2 failed: " + status.message());

            WebView2Host.updateBounds(ownerHandle, 10, 10, 400, 300);
            Thread.sleep(150L);
            WebView2Host.hide();
            Thread.sleep(100L);
        } finally {
            WebView2Host.shutdown();
            WebView2Host.setUserDataFolderForTest(null);
            User32.INSTANCE.DestroyWindow(owner);
            deleteBestEffort(tempDir);
        }
    }

    private static void deleteBestEffort(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // msedgewebview2.exe 可能在 Close 后异步释放 lockfile
                }
            });
        } catch (IOException ignored) {
            // 忽略临时目录枚举异常
        }
    }
}
