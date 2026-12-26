package io.wifi.starrailexpress.client.media;

import com.sun.jna.Platform;
import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.WinReg;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** 仅查找系统已安装的 Edge WebView2 运行时，不在模组内打包任何二进制文件。 */
public final class WebView2Locator {
    private static final String RUNTIME_CLIENT_GUID = "{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}";
    private static final String DLL_NAME = "EmbeddedBrowserWebView.dll";
    private static volatile Optional<Path> cached;

    private WebView2Locator() {
    }

    public static Optional<Path> findRuntimeDll() {
        Optional<Path> existing = cached;
        if (existing != null) {
            return existing;
        }
        synchronized (WebView2Locator.class) {
            if (cached == null) {
                cached = locate();
            }
            return cached;
        }
    }

    private static Optional<Path> locate() {
        if (!Platform.isWindows()) {
            return Optional.empty();
        }
        String arch = archDir();

        // 优先查询 EdgeUpdate 注册表（System WOW6432 / Native / Per-User）
        List<RegistryProbe> probes = List.of(
                new RegistryProbe(WinReg.HKEY_LOCAL_MACHINE,
                        "SOFTWARE\\WOW6432Node\\Microsoft\\EdgeUpdate\\Clients\\" + RUNTIME_CLIENT_GUID),
                new RegistryProbe(WinReg.HKEY_LOCAL_MACHINE,
                        "SOFTWARE\\Microsoft\\EdgeUpdate\\Clients\\" + RUNTIME_CLIENT_GUID),
                new RegistryProbe(WinReg.HKEY_CURRENT_USER,
                        "SOFTWARE\\Microsoft\\EdgeUpdate\\Clients\\" + RUNTIME_CLIENT_GUID)
        );
        for (RegistryProbe probe : probes) {
            Optional<Path> found = probeRegistry(probe, arch);
            if (found.isPresent()) {
                return found;
            }
        }

        // 回退扫描标准安装目录，选取版本号最高的目录
        List<String> roots = new ArrayList<>();
        addEnvSubdir(roots, "ProgramFiles(x86)", "Microsoft\\EdgeWebView\\Application");
        addEnvSubdir(roots, "ProgramFiles", "Microsoft\\EdgeWebView\\Application");
        addEnvSubdir(roots, "LocalAppData", "Microsoft\\EdgeWebView\\Application");
        addEnvSubdir(roots, "ProgramFiles(x86)", "Microsoft\\Edge\\Application");
        addEnvSubdir(roots, "ProgramFiles", "Microsoft\\Edge\\Application");
        for (String root : roots) {
            Optional<Path> found = scanApplicationDir(Path.of(root), arch);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private record RegistryProbe(WinReg.HKEY root, String key) {
    }

    private static Optional<Path> probeRegistry(RegistryProbe probe, String arch) {
        try {
            if (!Advapi32Util.registryKeyExists(probe.root(), probe.key())) {
                return Optional.empty();
            }
            String pv = readString(probe.root(), probe.key(), "pv");
            String location = readString(probe.root(), probe.key(), "location");
            if (location == null || location.isBlank()) {
                location = readString(probe.root(), probe.key(), "ebwebview");
            }
            if (location == null || location.isBlank()) {
                return Optional.empty();
            }
            Path base = Path.of(location);
            if (pv != null && !pv.isBlank()) {
                Path candidate = base.resolve(pv).resolve("EBWebView").resolve(arch).resolve(DLL_NAME);
                if (Files.isRegularFile(candidate)) {
                    return Optional.of(candidate);
                }
            }
            return scanApplicationDir(base, arch);
        } catch (Throwable ignored) {
            return Optional.empty();
        }
    }

    private static String readString(WinReg.HKEY root, String key, String valueName) {
        try {
            if (Advapi32Util.registryValueExists(root, key, valueName)) {
                return Advapi32Util.registryGetStringValue(root, key, valueName);
            }
        } catch (Throwable ignored) {
            // 忽略无权限或类型不匹配的注册表项
        }
        return null;
    }

    private static void addEnvSubdir(List<String> list, String envVar, String suffix) {
        String val = System.getenv(envVar);
        if (val != null && !val.isBlank()) {
            list.add(Path.of(val).resolve(suffix).toString());
        }
    }

    private static Optional<Path> scanApplicationDir(Path appDir, String arch) {
        if (!Files.isDirectory(appDir)) {
            return Optional.empty();
        }
        Path direct = appDir.resolve("EBWebView").resolve(arch).resolve(DLL_NAME);
        if (Files.isRegularFile(direct)) {
            return Optional.of(direct);
        }
        List<Path> versionDirs = new ArrayList<>();
        try (Stream<Path> stream = Files.list(appDir)) {
            stream.filter(Files::isDirectory).forEach(dir -> {
                String name = dir.getFileName().toString();
                if (!name.isEmpty() && Character.isDigit(name.charAt(0))) {
                    versionDirs.add(dir);
                }
            });
        } catch (IOException ignored) {
            return Optional.empty();
        }
        versionDirs.sort((a, b) -> compareVersions(b.getFileName().toString(), a.getFileName().toString()));
        for (Path versionDir : versionDirs) {
            Path candidate = versionDir.resolve("EBWebView").resolve(arch).resolve(DLL_NAME);
            if (Files.isRegularFile(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    private static int compareVersions(String a, String b) {
        String[] pa = a.split("\\.");
        String[] pb = b.split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) {
                return Integer.compare(va, vb);
            }
        }
        return a.compareTo(b);
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static String archDir() {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        if (arch.contains("aarch64") || arch.contains("arm64")) {
            return "arm64";
        }
        if ("x86".equals(arch) || "i386".equals(arch) || "i686".equals(arch)) {
            return "x86";
        }
        return "x64";
    }
}
