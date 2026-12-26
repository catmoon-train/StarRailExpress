package io.wifi.starrailexpress.client.media;

import com.sun.jna.Callback;
import com.sun.jna.CallbackReference;
import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.LongByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 零内置依赖的 Windows Edge WebView2 宿主。
 * 直接通过 JNA 调用系统 EmbeddedBrowserWebView.dll 的 CreateWebViewEnvironmentWithOptionsInternal，
 * 在独立 Win32 STA 线程上维护可复用的 owned WS_POPUP 窗口，避免与 GLFW 线程产生 attach 死锁。
 */
public final class WebView2Host {
    public enum State {
        IDLE,
        INITIALIZING,
        READY,
        UNAVAILABLE,
        ERROR
    }

    public record Status(State state, String message) {
    }

    @Structure.FieldOrder({"left", "top", "right", "bottom"})
    public static class RectByValue extends Structure implements Structure.ByValue {
        public int left;
        public int top;
        public int right;
        public int bottom;

        public RectByValue(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            write();
        }
    }

    private interface NativeKernel32 extends StdCallLibrary {
        NativeKernel32 INSTANCE = Native.load("kernel32", NativeKernel32.class, W32APIOptions.DEFAULT_OPTIONS);
        int LOAD_WITH_ALTERED_SEARCH_PATH = 0x00000008;

        Pointer LoadLibraryExW(WString lpLibFileName, Pointer hFile, int dwFlags);
        boolean FreeLibrary(Pointer hModule);
    }

    // GetProcAddress 仅接受 ANSI 函数名；不可与 DEFAULT_OPTIONS(UNICODE) 混用。
    private interface NativeKernel32Ansi extends StdCallLibrary {
        NativeKernel32Ansi INSTANCE = Native.load("kernel32", NativeKernel32Ansi.class, W32APIOptions.ASCII_OPTIONS);

        Pointer GetProcAddress(Pointer hModule, String lpProcName);
    }

    private interface NativeUser32 extends StdCallLibrary {
        NativeUser32 INSTANCE = Native.load("user32", NativeUser32.class, W32APIOptions.DEFAULT_OPTIONS);
        int GWLP_HWNDPARENT = -8;
        int SWP_NOZORDER = 0x0004;
        int SWP_NOACTIVATE = 0x0010;
        int SW_HIDE = 0;
        int SW_SHOWNOACTIVATE = 4;
        int WS_EX_TOOLWINDOW = 0x00000080;

        boolean ClientToScreen(WinDef.HWND hWnd, WinDef.POINT lpPoint);
        boolean IsIconic(WinDef.HWND hWnd);
        Pointer SetWindowLongPtrW(WinDef.HWND hWnd, int nIndex, Pointer dwNewLong);
        Pointer SetWindowLongW(WinDef.HWND hWnd, int nIndex, Pointer dwNewLong);
    }

    // COM QueryInterface / AddRef / Release / Invoke callbacks
    private interface QueryInterfaceCb extends StdCallLibrary.StdCallCallback {
        int invoke(Pointer thisPtr, Pointer riid, PointerByReference ppvObject);
    }

    private interface AddRefCb extends StdCallLibrary.StdCallCallback {
        int invoke(Pointer thisPtr);
    }

    private interface ReleaseCb extends StdCallLibrary.StdCallCallback {
        int invoke(Pointer thisPtr);
    }

    private interface EnvCompletedCb extends StdCallLibrary.StdCallCallback {
        int invoke(Pointer thisPtr, int errorCode, Pointer createdEnvironment);
    }

    private interface ControllerCompletedCb extends StdCallLibrary.StdCallCallback {
        int invoke(Pointer thisPtr, int errorCode, Pointer createdController);
    }

    private interface AcceleratorKeyCb extends StdCallLibrary.StdCallCallback {
        int invoke(Pointer thisPtr, Pointer sender, Pointer args);
    }

    /** 持有 COM 回调与虚表的强引用，防止 WebView2 仍持有裸指针时被 GC 回收。 */
    private static final class ComHandler {
        final Memory objectMem;
        final Memory vtblMem;
        final List<Callback> callbacks = new ArrayList<>(4);
        final AtomicInteger refCount = new AtomicInteger(1);

        ComHandler(Callback invokeCallback) {
            QueryInterfaceCb qi = (thisPtr, riid, ppvObject) -> {
                if (ppvObject == null) {
                    return E_POINTER;
                }
                if (riid != null && isRejectedAgileOrMarshal(riid)) {
                    ppvObject.setValue(Pointer.NULL);
                    return E_NOINTERFACE;
                }
                ppvObject.setValue(thisPtr);
                refCount.incrementAndGet();
                return S_OK;
            };
            AddRefCb addRef = thisPtr -> refCount.incrementAndGet();
            ReleaseCb release = thisPtr -> Math.max(0, refCount.decrementAndGet());

            callbacks.add(qi);
            callbacks.add(addRef);
            callbacks.add(release);
            callbacks.add(invokeCallback);

            int ptrSize = Native.POINTER_SIZE;
            vtblMem = new Memory(4L * ptrSize);
            vtblMem.setPointer(0L, CallbackReference.getFunctionPointer(qi));
            vtblMem.setPointer(ptrSize, CallbackReference.getFunctionPointer(addRef));
            vtblMem.setPointer(2L * ptrSize, CallbackReference.getFunctionPointer(release));
            vtblMem.setPointer(3L * ptrSize, CallbackReference.getFunctionPointer(invokeCallback));

            objectMem = new Memory(ptrSize);
            objectMem.setPointer(0L, vtblMem);
        }

        Pointer pointer() {
            return objectMem;
        }
    }

    private enum NavKind {
        NONE,
        URL,
        HTML
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(WebView2Host.class);
    private static final int S_OK = 0;
    private static final int E_NOINTERFACE = 0x80004002;
    private static final int E_POINTER = 0x80004003;
    private static final int WM_APP = 0x8000;
    private static final int WM_DRAIN_QUEUE = WM_APP + 1;
    private static final int VK_ESCAPE = 0x1B;
    private static final String HOST_CLASS_NAME = "SRE_WebView2_Host_Wnd";

    // COM vtable indices (0-based, IUnknown occupies 0..2)
    private static final int ENV_CREATE_CONTROLLER = 3;
    private static final int CTRL_PUT_IS_VISIBLE = 4;
    private static final int CTRL_PUT_BOUNDS = 6;
    private static final int CTRL_ADD_ACCELERATOR = 19;
    private static final int CTRL_NOTIFY_POS_CHANGED = 23;
    private static final int CTRL_CLOSE = 24;
    private static final int CTRL_GET_CORE_WEBVIEW2 = 25;
    private static final int WV_NAVIGATE = 5;
    private static final int WV_NAVIGATE_TO_STRING = 6;
    private static final int ACCEL_GET_KEY_KIND = 3;
    private static final int ACCEL_GET_VIRTUAL_KEY = 4;
    private static final int ACCEL_PUT_HANDLED = 8;

    private static final Guid.GUID IID_IAGILE_OBJECT = new Guid.GUID("{94EA2B94-E9CC-49E0-C0FF-EE64CA8F5B90}");
    private static final Guid.GUID IID_IMARSHAL = new Guid.GUID("{00000003-0000-0000-C000-000000000046}");
    private static final Guid.GUID IID_IMARSHAL2 = new Guid.GUID("{000001CF-0000-0000-C000-000000000046}");

    private static final Object LOCK = new Object();
    private static final ConcurrentLinkedQueue<Runnable> TASK_QUEUE = new ConcurrentLinkedQueue<>();
    private static volatile Status status = new Status(State.IDLE, "");

    // STA thread state (only mutated on STA thread or under LOCK during startup/shutdown)
    private static Thread staThread;
    private static WinDef.HWND hostHwnd;
    private static WinUser.WindowProc hostWndProc;
    private static volatile boolean classRegistered;
    private static volatile boolean staStopping;
    private static Pointer webViewDll;
    private static Function createEnvFn;
    private static Pointer environmentPtr;
    private static Pointer controllerPtr;
    private static Pointer webViewPtr;
    private static ComHandler envHandler;
    private static ComHandler controllerHandler;
    private static ComHandler acceleratorHandler;
    private static Path customUserDataFolder;

    // Navigation & bounds state (STA thread owned)
    private static long currentOwnerHwnd;
    private static NavKind pendingNavKind = NavKind.NONE;
    private static String pendingNavContent = "";
    private static boolean pendingVisible;
    private static int lastScreenX = Integer.MIN_VALUE;
    private static int lastScreenY = Integer.MIN_VALUE;
    private static int lastWidth = -1;
    private static int lastHeight = -1;
    private static volatile Runnable onEscapeCallback;

    private WebView2Host() {
    }

    public static boolean isSupported() {
        return Platform.isWindows() && WebView2Locator.findRuntimeDll().isPresent();
    }

    public static Status status() {
        return status;
    }

    /** 供无 Minecraft 实例的冒烟测试指定独立数据目录。 */
    static void setUserDataFolderForTest(Path folder) {
        customUserDataFolder = folder;
    }

    public static long currentMinecraftHwnd() {
        if (!Platform.isWindows()) {
            return 0L;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getWindow() == null) {
                return 0L;
            }
            return GLFWNativeWin32.glfwGetWin32Window(mc.getWindow().getWindow());
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    public static void showUrl(long ownerHwnd, String url, int clientX, int clientY, int width, int height, Runnable onEscape) {
        showInternal(ownerHwnd, NavKind.URL, url == null ? "about:blank" : url, clientX, clientY, width, height, onEscape);
    }

    public static void showHtml(long ownerHwnd, String html, int clientX, int clientY, int width, int height, Runnable onEscape) {
        showInternal(ownerHwnd, NavKind.HTML, html == null ? "" : html, clientX, clientY, width, height, onEscape);
    }

    private static void showInternal(long ownerHwnd, NavKind kind, String content,
                                     int clientX, int clientY, int width, int height, Runnable onEscape) {
        if (!isSupported()) {
            status = new Status(State.UNAVAILABLE, "WebView2 runtime not found");
            return;
        }
        onEscapeCallback = onEscape;
        ensureStaStarted(ownerHwnd);
        postToSta(() -> {
            pendingNavKind = kind;
            pendingNavContent = content;
            pendingVisible = true;
            attachOwnerIfNeeded(ownerHwnd);
            applyBoundsOnSta(ownerHwnd, clientX, clientY, width, height, true);
            if (controllerPtr == null) {
                initWebViewOnSta();
            } else {
                applyVisibilityAndNavOnSta();
            }
        });
    }

    public static void updateBounds(long ownerHwnd, int clientX, int clientY, int width, int height) {
        if (staThread == null || !staThread.isAlive()) {
            return;
        }
        postToSta(() -> {
            if (!pendingVisible) {
                return;
            }
            attachOwnerIfNeeded(ownerHwnd);
            applyBoundsOnSta(ownerHwnd, clientX, clientY, width, height, false);
        });
    }

    public static void reload() {
        if (staThread == null || !staThread.isAlive()) {
            return;
        }
        postToSta(() -> {
            if (webViewPtr != null && pendingNavKind != NavKind.NONE) {
                navigateOnSta(pendingNavKind, pendingNavContent);
            }
        });
    }

    public static void hide() {
        if (staThread == null || !staThread.isAlive()) {
            return;
        }
        onEscapeCallback = null;
        postToSta(() -> {
            pendingVisible = false;
            pendingNavKind = NavKind.NONE;
            pendingNavContent = "";
            if (hostHwnd != null) {
                User32.INSTANCE.ShowWindow(hostHwnd, NativeUser32.SW_HIDE);
            }
            if (controllerPtr != null) {
                invokeInt(controllerPtr, CTRL_PUT_IS_VISIBLE, controllerPtr, 0);
            }
            if (webViewPtr != null) {
                invokeInt(webViewPtr, WV_NAVIGATE, webViewPtr, new WString("about:blank"));
            }
        });
    }

    public static void shutdown() {
        Thread thread;
        WinDef.HWND hwnd;
        synchronized (LOCK) {
            thread = staThread;
            hwnd = hostHwnd;
            if (thread == null || !thread.isAlive()) {
                staThread = null;
                hostHwnd = null;
                status = new Status(State.IDLE, "");
                return;
            }
            staStopping = true;
        }
        CountDownLatch done = new CountDownLatch(1);
        TASK_QUEUE.add(() -> {
            try {
                cleanupComAndWindowOnSta();
                User32.INSTANCE.PostQuitMessage(0);
            } finally {
                done.countDown();
            }
        });
        if (hwnd != null) {
            User32.INSTANCE.PostMessage(hwnd, WM_DRAIN_QUEUE, new WinDef.WPARAM(0), new WinDef.LPARAM(0));
        }
        try {
            done.await(1500, TimeUnit.MILLISECONDS);
            thread.join(1000);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            synchronized (LOCK) {
                staThread = null;
                hostHwnd = null;
                staStopping = false;
                TASK_QUEUE.clear();
                status = new Status(State.IDLE, "");
            }
        }
    }

    private static void ensureStaStarted(long initialOwnerHwnd) {
        synchronized (LOCK) {
            if (staThread != null && staThread.isAlive() && !staStopping) {
                return;
            }
            staStopping = false;
            CountDownLatch readyLatch = new CountDownLatch(1);
            Thread thread = new Thread(() -> runStaLoop(initialOwnerHwnd, readyLatch), "SRE-WebView2-STA");
            thread.setDaemon(true);
            staThread = thread;
            thread.start();
            try {
                readyLatch.await(3000, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static void postToSta(Runnable task) {
        TASK_QUEUE.add(task);
        WinDef.HWND hwnd = hostHwnd;
        if (hwnd != null) {
            User32.INSTANCE.PostMessage(hwnd, WM_DRAIN_QUEUE, new WinDef.WPARAM(0), new WinDef.LPARAM(0));
        }
    }

    private static void runStaLoop(long initialOwnerHwnd, CountDownLatch readyLatch) {
        int coInit = Ole32.INSTANCE.CoInitializeEx(Pointer.NULL, Ole32.COINIT_APARTMENTTHREADED).intValue();
        boolean shouldUninit = coInit == 0 || coInit == 1;
        try {
            WinDef.HINSTANCE hInstance = Kernel32.INSTANCE.GetModuleHandle(null);
            if (hostWndProc == null) {
                hostWndProc = (hWnd, uMsg, wParam, lParam) -> {
                    if (uMsg == WM_DRAIN_QUEUE) {
                        drainTasks();
                        return new WinDef.LRESULT(0);
                    }
                    return User32.INSTANCE.DefWindowProc(hWnd, uMsg, wParam, lParam);
                };
            }
            if (!classRegistered) {
                WinUser.WNDCLASSEX wndClass = new WinUser.WNDCLASSEX();
                wndClass.cbSize = wndClass.size();
                wndClass.style = 0;
                wndClass.lpfnWndProc = hostWndProc;
                wndClass.hInstance = hInstance;
                wndClass.lpszClassName = HOST_CLASS_NAME;
                short atom = User32.INSTANCE.RegisterClassEx(wndClass).shortValue();
                if (atom != 0) {
                    classRegistered = true;
                }
            }
            WinDef.HWND owner = initialOwnerHwnd != 0L ? new WinDef.HWND(new Pointer(initialOwnerHwnd)) : null;
            int style = WinUser.WS_POPUP | WinUser.WS_CLIPCHILDREN;
            hostHwnd = User32.INSTANCE.CreateWindowEx(
                    NativeUser32.WS_EX_TOOLWINDOW,
                    HOST_CLASS_NAME,
                    "SRE WebView2 Host",
                    style,
                    0, 0, 1, 1,
                    owner,
                    null,
                    hInstance,
                    null);
            currentOwnerHwnd = initialOwnerHwnd;
            if (hostHwnd == null) {
                status = new Status(State.ERROR, "CreateWindowEx failed: " + Kernel32.INSTANCE.GetLastError());
                readyLatch.countDown();
                return;
            }
            readyLatch.countDown();
            drainTasks();

            WinUser.MSG msg = new WinUser.MSG();
            while (User32.INSTANCE.GetMessage(msg, null, 0, 0) > 0) {
                User32.INSTANCE.TranslateMessage(msg);
                User32.INSTANCE.DispatchMessage(msg);
            }
        } catch (Throwable t) {
            LOGGER.warn("WebView2 STA 线程异常: {}", t.toString());
            status = new Status(State.ERROR, t.toString());
            readyLatch.countDown();
        } finally {
            cleanupComAndWindowOnSta();
            if (shouldUninit) {
                try {
                    Ole32.INSTANCE.CoUninitialize();
                } catch (Throwable ignored) {
                    // 忽略退出阶段的 COM 反初始化异常
                }
            }
        }
    }

    private static void drainTasks() {
        Runnable task;
        while ((task = TASK_QUEUE.poll()) != null) {
            try {
                task.run();
            } catch (Throwable t) {
                LOGGER.warn("WebView2 任务执行失败: {}", t.toString());
                status = new Status(State.ERROR, t.toString());
            }
        }
    }

    private static void attachOwnerIfNeeded(long ownerHwnd) {
        if (hostHwnd == null || ownerHwnd == currentOwnerHwnd) {
            return;
        }
        currentOwnerHwnd = ownerHwnd;
        WinDef.HWND owner = ownerHwnd != 0L ? new WinDef.HWND(new Pointer(ownerHwnd)) : null;
        Pointer ownerPtr = owner == null ? Pointer.NULL : owner.getPointer();
        if (Native.POINTER_SIZE == 8) {
            NativeUser32.INSTANCE.SetWindowLongPtrW(hostHwnd, NativeUser32.GWLP_HWNDPARENT, ownerPtr);
        } else {
            NativeUser32.INSTANCE.SetWindowLongW(hostHwnd, NativeUser32.GWLP_HWNDPARENT, ownerPtr);
        }
    }

    private static void applyBoundsOnSta(long ownerHwnd, int clientX, int clientY, int width, int height, boolean forceShow) {
        if (hostHwnd == null) {
            return;
        }
        int safeW = Math.max(1, width);
        int safeH = Math.max(1, height);
        int screenX = clientX;
        int screenY = clientY;
        if (ownerHwnd != 0L) {
            WinDef.HWND owner = new WinDef.HWND(new Pointer(ownerHwnd));
            if (NativeUser32.INSTANCE.IsIconic(owner)) {
                User32.INSTANCE.ShowWindow(hostHwnd, NativeUser32.SW_HIDE);
                if (controllerPtr != null) {
                    invokeInt(controllerPtr, CTRL_PUT_IS_VISIBLE, controllerPtr, 0);
                }
                return;
            }
            WinDef.POINT pt = new WinDef.POINT(clientX, clientY);
            if (NativeUser32.INSTANCE.ClientToScreen(owner, pt)) {
                screenX = pt.x;
                screenY = pt.y;
            }
        }
        boolean changed = forceShow || screenX != lastScreenX || screenY != lastScreenY
                || safeW != lastWidth || safeH != lastHeight;
        if (!changed) {
            return;
        }
        lastScreenX = screenX;
        lastScreenY = screenY;
        lastWidth = safeW;
        lastHeight = safeH;

        User32.INSTANCE.SetWindowPos(hostHwnd, null, screenX, screenY, safeW, safeH,
                NativeUser32.SWP_NOZORDER | NativeUser32.SWP_NOACTIVATE);
        if (pendingVisible) {
            User32.INSTANCE.ShowWindow(hostHwnd, NativeUser32.SW_SHOWNOACTIVATE);
        }
        if (controllerPtr != null) {
            RectByValue bounds = new RectByValue(0, 0, safeW, safeH);
            invokeInt(controllerPtr, CTRL_PUT_BOUNDS, controllerPtr, bounds);
            invokeInt(controllerPtr, CTRL_NOTIFY_POS_CHANGED, controllerPtr);
        }
    }

    private static void initWebViewOnSta() {
        if (status.state() == State.INITIALIZING || environmentPtr != null || controllerPtr != null) {
            return;
        }
        Optional<Path> dllOpt = WebView2Locator.findRuntimeDll();
        if (dllOpt.isEmpty()) {
            status = new Status(State.UNAVAILABLE, "WebView2 runtime not found");
            return;
        }
        status = new Status(State.INITIALIZING, "");
        try {
            if (createEnvFn == null) {
                Path dllPath = dllOpt.get();
                webViewDll = NativeKernel32.INSTANCE.LoadLibraryExW(
                        new WString(dllPath.toString()), Pointer.NULL, NativeKernel32.LOAD_WITH_ALTERED_SEARCH_PATH);
                if (webViewDll == null) {
                    status = new Status(State.ERROR, "LoadLibraryExW failed: " + Kernel32.INSTANCE.GetLastError());
                    return;
                }
                Pointer proc = NativeKernel32Ansi.INSTANCE.GetProcAddress(webViewDll, "CreateWebViewEnvironmentWithOptionsInternal");
                if (proc == null) {
                    status = new Status(State.ERROR, "CreateWebViewEnvironmentWithOptionsInternal export missing");
                    return;
                }
                createEnvFn = Function.getFunction(proc, Function.ALT_CONVENTION);
            }
            Path userData = resolveUserDataFolder();
            Files.createDirectories(userData);

            EnvCompletedCb envCb = (thisPtr, hr, createdEnv) -> {
                if (hr != S_OK || createdEnv == null) {
                    String msg = String.format("CreateEnvironment failed: HRESULT=0x%08X", hr);
                    LOGGER.warn(msg);
                    status = new Status(State.ERROR, msg);
                    return S_OK;
                }
                addRef(createdEnv);
                environmentPtr = createdEnv;
                createControllerOnSta();
                return S_OK;
            };
            envHandler = new ComHandler(envCb);
            int hr = createEnvFn.invokeInt(new Object[]{
                    1,
                    0,
                    new WString(userData.toString()),
                    Pointer.NULL,
                    envHandler.pointer()
            });
            if (hr != S_OK) {
                String msg = String.format("CreateWebViewEnvironmentWithOptionsInternal returned HRESULT=0x%08X", hr);
                LOGGER.warn(msg);
                status = new Status(State.ERROR, msg);
            }
        } catch (Throwable t) {
            LOGGER.warn("初始化 WebView2 环境失败: {}", t.toString());
            status = new Status(State.ERROR, t.toString());
        }
    }

    private static void createControllerOnSta() {
        if (environmentPtr == null || hostHwnd == null) {
            return;
        }
        ControllerCompletedCb ctrlCb = (thisPtr, hr, createdController) -> {
            if (hr != S_OK || createdController == null) {
                String msg = String.format("CreateController failed: HRESULT=0x%08X", hr);
                LOGGER.warn(msg);
                status = new Status(State.ERROR, msg);
                return S_OK;
            }
            addRef(createdController);
            controllerPtr = createdController;

            PointerByReference wvOut = new PointerByReference();
            int wvHr = invokeInt(controllerPtr, CTRL_GET_CORE_WEBVIEW2, controllerPtr, wvOut);
            if (wvHr != S_OK || wvOut.getValue() == null) {
                String msg = String.format("get_CoreWebView2 failed: HRESULT=0x%08X", wvHr);
                LOGGER.warn(msg);
                status = new Status(State.ERROR, msg);
                return S_OK;
            }
            webViewPtr = wvOut.getValue();
            installEscapeAcceleratorOnSta();
            status = new Status(State.READY, "");
            if (pendingVisible) {
                applyVisibilityAndNavOnSta();
            } else {
                invokeInt(controllerPtr, CTRL_PUT_IS_VISIBLE, controllerPtr, 0);
            }
            return S_OK;
        };
        controllerHandler = new ComHandler(ctrlCb);
        int hr = invokeInt(environmentPtr, ENV_CREATE_CONTROLLER, environmentPtr, hostHwnd, controllerHandler.pointer());
        if (hr != S_OK) {
            String msg = String.format("CreateCoreWebView2Controller returned HRESULT=0x%08X", hr);
            LOGGER.warn(msg);
            status = new Status(State.ERROR, msg);
        }
    }

    private static void installEscapeAcceleratorOnSta() {
        if (controllerPtr == null) {
            return;
        }
        AcceleratorKeyCb accelCb = (thisPtr, sender, args) -> {
            if (args == null) {
                return S_OK;
            }
            IntByReference kindRef = new IntByReference();
            IntByReference vkRef = new IntByReference();
            if (invokeInt(args, ACCEL_GET_KEY_KIND, args, kindRef) == S_OK
                    && invokeInt(args, ACCEL_GET_VIRTUAL_KEY, args, vkRef) == S_OK
                    && kindRef.getValue() == 0
                    && vkRef.getValue() == VK_ESCAPE) {
                invokeInt(args, ACCEL_PUT_HANDLED, args, 1);
                Runnable cb = onEscapeCallback;
                if (cb != null) {
                    dispatchToMinecraft(cb);
                }
            }
            return S_OK;
        };
        acceleratorHandler = new ComHandler(accelCb);
        LongByReference token = new LongByReference();
        invokeInt(controllerPtr, CTRL_ADD_ACCELERATOR, controllerPtr, acceleratorHandler.pointer(), token);
    }

    private static void applyVisibilityAndNavOnSta() {
        if (controllerPtr == null || hostHwnd == null) {
            return;
        }
        int w = Math.max(1, lastWidth);
        int h = Math.max(1, lastHeight);
        RectByValue bounds = new RectByValue(0, 0, w, h);
        invokeInt(controllerPtr, CTRL_PUT_BOUNDS, controllerPtr, bounds);
        invokeInt(controllerPtr, CTRL_PUT_IS_VISIBLE, controllerPtr, 1);
        invokeInt(controllerPtr, CTRL_NOTIFY_POS_CHANGED, controllerPtr);
        User32.INSTANCE.ShowWindow(hostHwnd, NativeUser32.SW_SHOWNOACTIVATE);
        if (pendingNavKind != NavKind.NONE) {
            navigateOnSta(pendingNavKind, pendingNavContent);
        }
    }

    private static void navigateOnSta(NavKind kind, String content) {
        if (webViewPtr == null) {
            return;
        }
        if (kind == NavKind.HTML) {
            invokeInt(webViewPtr, WV_NAVIGATE_TO_STRING, webViewPtr, new WString(content));
        } else if (kind == NavKind.URL) {
            invokeInt(webViewPtr, WV_NAVIGATE, webViewPtr, new WString(content));
        }
    }

    private static void cleanupComAndWindowOnSta() {
        if (controllerPtr != null) {
            try {
                invokeInt(controllerPtr, CTRL_CLOSE, controllerPtr);
            } catch (Throwable ignored) {
                // 忽略退出时关闭控制器异常
            }
        }
        release(webViewPtr);
        webViewPtr = null;
        release(controllerPtr);
        controllerPtr = null;
        release(environmentPtr);
        environmentPtr = null;
        envHandler = null;
        controllerHandler = null;
        acceleratorHandler = null;
        if (hostHwnd != null) {
            try {
                User32.INSTANCE.DestroyWindow(hostHwnd);
            } catch (Throwable ignored) {
                // 忽略窗口销毁异常
            }
            hostHwnd = null;
        }
        lastScreenX = Integer.MIN_VALUE;
        lastScreenY = Integer.MIN_VALUE;
        lastWidth = -1;
        lastHeight = -1;
        pendingVisible = false;
        pendingNavKind = NavKind.NONE;
        pendingNavContent = "";
    }

    private static Path resolveUserDataFolder() {
        if (customUserDataFolder != null) {
            return customUserDataFolder;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gameDirectory != null) {
                return mc.gameDirectory.toPath().resolve("cache").resolve("sre_webview2");
            }
        } catch (Throwable ignored) {
            // 无 MC 实例时回退临时目录
        }
        return Path.of(System.getProperty("java.io.tmpdir"), "sre_webview2");
    }

    private static void dispatchToMinecraft(Runnable runnable) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.execute(runnable);
                return;
            }
        } catch (Throwable ignored) {
            // 测试环境直接回调
        }
        runnable.run();
    }

    private static boolean isRejectedAgileOrMarshal(Pointer riid) {
        return guidEquals(riid, IID_IAGILE_OBJECT)
                || guidEquals(riid, IID_IMARSHAL)
                || guidEquals(riid, IID_IMARSHAL2);
    }

    private static boolean guidEquals(Pointer ptr, Guid.GUID expected) {
        byte[] a = ptr.getByteArray(0, 16);
        byte[] b = expected.toByteArray();
        if (a.length != b.length) {
            return false;
        }
        for (int i = 0; i < 16; i++) {
            if (a[i] != b[i]) {
                return false;
            }
        }
        return true;
    }

    private static void addRef(Pointer comObj) {
        if (comObj != null) {
            invokeInt(comObj, 1, comObj);
        }
    }

    private static void release(Pointer comObj) {
        if (comObj != null) {
            try {
                invokeInt(comObj, 2, comObj);
            } catch (Throwable ignored) {
                // 忽略 COM Release 异常
            }
        }
    }

    private static int invokeInt(Pointer comObj, int vtableIndex, Object... args) {
        Pointer vtbl = comObj.getPointer(0L);
        Pointer fnPtr = vtbl.getPointer((long) vtableIndex * Native.POINTER_SIZE);
        Function fn = Function.getFunction(fnPtr, Function.ALT_CONVENTION);
        return fn.invokeInt(args);
    }
}
