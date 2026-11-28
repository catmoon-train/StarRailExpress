/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mapsystem;

import io.wifi.starrailexpress.SRE;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * 地图系统专用异步工作线程池：负责磁盘 I/O、DEFLATE 编解码、SHA-256 校验、调色板预解析及编辑草稿落盘。
 * 保证所有耗时压缩与文件读写都在后台线程完成，不阻塞服务端主线程与客户端渲染线程。
 */
public final class MapAsyncExecutor {
    private static final AtomicInteger THREAD_ID = new AtomicInteger(1);
    private static final ExecutorService IO_POOL = Executors.newFixedThreadPool(
            Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)),
            runnable -> {
                Thread t = new Thread(runnable, "sre-map-io-" + THREAD_ID.getAndIncrement());
                t.setDaemon(true);
                return t;
            });

    private MapAsyncExecutor() {
    }

    public static Executor executor() {
        return IO_POOL;
    }

    public static <T> CompletableFuture<T> supplyAsync(Supplier<T> supplier) {
        return CompletableFuture.supplyAsync(supplier, IO_POOL);
    }

    public static CompletableFuture<Void> runAsync(Runnable runnable) {
        return CompletableFuture.runAsync(() -> {
            try {
                runnable.run();
            } catch (Throwable t) {
                SRE.LOGGER.error("[MapSystem] Uncaught error in async map task", t);
            }
        }, IO_POOL);
    }
}
