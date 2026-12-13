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

package io.wifi.starrailexpress.network.cy.client;
import io.wifi.utils.SreI18n;


import io.wifi.starrailexpress.network.cy.config.CYClientConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Scanner;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 控制台客户端 - 提供交互式命令行界面
 * 支持重连机制和多种服务器操作命令
 */
public class ConsoleClient {
    private static final Logger logger = LoggerFactory.getLogger(ConsoleClient.class);
    
    private DataAccessClient client;
    private CYClientConfig config;
    private AtomicBoolean isConnected = new AtomicBoolean(false);
    private AtomicBoolean isRunning = new AtomicBoolean(true);
    private Scanner scanner;
    
    public ConsoleClient(CYClientConfig config) {
        this.config = config;
        this.scanner = new Scanner(System.in);
        this.client = new DataAccessClient(config.getHost(), config.getPort());
        // 设置客户端超时
        this.client.setTimeout(config.getConnectionTimeout());
    }
    
    /**
     * 启动控制台客户端
     */
    public void start() {
        System.out.println(SreI18n.tr("sre.auto.df2c79cc6138"));
        System.out.println(SreI18n.tr("sre.auto.063fdc52429f") + config.getHost() + ":" + config.getPort());
        System.out.println(SreI18n.tr("sre.auto.00ea69fa6e62"));
        System.out.println(SreI18n.tr("sre.auto.3b679c040637"));
        System.out.println();
        
        // 尝试初始连接
        if (!connectWithRetry()) {
            System.out.println(SreI18n.tr("sre.auto.325329a4f4e9"));
            standbyMode();
        }
        
        // 主循环
        while (isRunning.get()) {
            try {
                System.out.print("> ");
                String input = scanner.nextLine().trim();
                
                if (input.isEmpty()) continue;
                
                handleCommand(input);
                
            } catch (Exception e) {
                System.err.println(SreI18n.tr("sre.auto.3266439a063f") + e.getMessage());
                logger.error("命令执行异常", e);
            }
        }
        
        // 清理资源
        cleanup();
    }
    
    /**
     * 带重试的连接方法
     */
    private boolean connectWithRetry() {
        int maxRetries = config.getMaxRetries();
        int retryDelay = config.getRetryDelay();
        
        for (int i = 1; i <= maxRetries; i++) {
            System.out.println(SreI18n.tr("sre.auto.4d1c5c81072b") + i + "/" + maxRetries + SreI18n.tr("sre.auto.370ae223d5d9"));
            
            if (client.connect()) {
                System.out.println(SreI18n.tr("sre.auto.9beb353b013e"));
                
                if (client.authenticate()) {
                    System.out.println(SreI18n.tr("sre.auto.578d8c74c027"));
                    isConnected.set(true);
                    return true;
                } else {
                    System.out.println(SreI18n.tr("sre.auto.76706f112d86"));
                    client.disconnect();
                }
            } else {
                System.out.println(SreI18n.tr("sre.auto.4ac9c43c2758"));
            }
            
            if (i < maxRetries) {
                System.out.println(SreI18n.tr("sre.auto.22f238b5e56f") + (retryDelay / 1000) + SreI18n.tr("sre.auto.d749c657a097"));
                try {
                    Thread.sleep(retryDelay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        
        return false;
    }
    
    /**
     * 待机模式 - 等待用户命令或自动重连
     */
    private void standbyMode() {
        System.out.println(SreI18n.tr("sre.auto.ea0cb72ab2a6"));
        System.out.println(SreI18n.tr("sre.auto.13a1ca30943e"));
        System.out.println(SreI18n.tr("sre.auto.6327bfafc03f"));
        System.out.println(SreI18n.tr("sre.auto.a9dd092883b4"));
        System.out.println(SreI18n.tr("sre.auto.854254038c9f"));
        System.out.println(SreI18n.tr("sre.auto.7a749cf6c806"));
        System.out.println();
        
        while (isRunning.get() && !isConnected.get()) {
            try {
                System.out.print(SreI18n.tr("sre.auto.dc08d3006b96"));
                String input = scanner.nextLine().trim();
                
                switch (input.toLowerCase()) {
                    case "reconnect":
                        if (connectWithRetry()) {
                            System.out.println(SreI18n.tr("sre.auto.c5c01b200b2a"));
                            return; // 退出待机模式
                        }
                        break;
                    case "config":
                        handleConfigCommands();
                        break;
                    case "quit":
                    case "exit":
                        isRunning.set(false);
                        return;
                    case "status":
                        System.out.println(SreI18n.tr("sre.auto.8958d4462236"));
                        System.out.println(SreI18n.tr("sre.auto.1e719424cc95") + config.getHost() + ":" + config.getPort());
                        break;
                    case "":
                        // 空命令，继续循环
                        break;
                    default:
                        System.out.println(SreI18n.tr("sre.auto.4c39d62b3573") + input);
                        System.out.println(SreI18n.tr("sre.auto.adc4c51204ae"));
                }
                
            } catch (Exception e) {
                System.err.println(SreI18n.tr("sre.auto.1423eb861196") + e.getMessage());
            }
        }
    }
    
    /**
     * 处理用户命令
     */
    private void handleCommand(String command) {
        String[] parts = command.split("\\s+");
        String cmd = parts[0].toLowerCase();
        
        switch (cmd) {
            case "help":
                showHelp();
                break;
            case "connect":
                handleConnect();
                break;
            case "disconnect":
                handleDisconnect();
                break;
            case "status":
                showStatus();
                break;
            case "ping":
                handlePing();
                break;
            case "getconfig":
                handleGetConfig();
                break;
            case "getplayers":
                handleGetPlayers();
                break;
            case "getservers":
                handleGetServers();
                break;
            case "getplayer":
                handleGetPlayer(parts);
                break;
            case "config":
                handleConfigCommands();
                break;
            case "quit":
            case "exit":
                isRunning.set(false);
                break;
            default:
                System.out.println(SreI18n.tr("sre.auto.4c39d62b3573") + cmd);
                System.out.println(SreI18n.tr("sre.auto.00ea69fa6e62"));
        }
    }
    
    /**
     * 显示帮助信息
     */
    private void showHelp() {
        System.out.println(SreI18n.tr("sre.auto.b4da8b94cfe8"));
        System.out.println(SreI18n.tr("sre.auto.d9fe13bd53dd"));
        System.out.println(SreI18n.tr("sre.auto.99f69b08876f"));
        System.out.println(SreI18n.tr("sre.auto.6c53a4de8de4"));
        System.out.println(SreI18n.tr("sre.auto.c1ba6167c1cf"));
        System.out.println(SreI18n.tr("sre.auto.0707e852e672"));
        System.out.println(SreI18n.tr("sre.auto.0ab8ad8ec2d7"));
        System.out.println(SreI18n.tr("sre.auto.c682500a7220"));
        System.out.println(SreI18n.tr("sre.auto.0cfda738a4a0"));
        System.out.println(SreI18n.tr("sre.auto.a24fd08b46f9"));
        System.out.println(SreI18n.tr("sre.auto.eef8164407fb"));
        System.out.println(SreI18n.tr("sre.auto.39e4ba7c8a2f"));
        System.out.println();
    }
    
    /**
     * 处理连接命令
     */
    private void handleConnect() {
        if (isConnected.get()) {
            System.out.println(SreI18n.tr("sre.auto.d3eaec730c96"));
            return;
        }
        
        if (connectWithRetry()) {
            System.out.println(SreI18n.tr("sre.auto.835340bbad5d"));
        } else {
            System.out.println(SreI18n.tr("sre.auto.ebe2c3d19f22"));
            standbyMode();
        }
    }
    
    /**
     * 处理断开连接命令
     */
    private void handleDisconnect() {
        if (!isConnected.get()) {
            System.out.println(SreI18n.tr("sre.auto.0ed334b3588a"));
            return;
        }
        
        client.disconnect();
        isConnected.set(false);
        System.out.println(SreI18n.tr("sre.auto.264d03b3e36c"));
    }
    
    /**
     * 显示状态信息
     */
    private void showStatus() {
        System.out.println(SreI18n.tr("sre.auto.27b331009459"));
        System.out.println(SreI18n.tr("sre.auto.8a2bb2c15ddb") + (isConnected.get() ? SreI18n.tr("sre.auto.c5ea9c6a7688") : SreI18n.tr("sre.auto.7f3a55b2e830")));
        System.out.println(SreI18n.tr("sre.auto.063fdc52429f") + config.getHost() + ":" + config.getPort());
        if (isConnected.get()) {
            System.out.println(SreI18n.tr("sre.auto.cebe4fe119f6"));
        }
        System.out.println();
    }
    
    /**
     * 处理心跳测试
     */
    private void handlePing() {
        if (!isConnected.get()) {
            System.out.println(SreI18n.tr("sre.auto.3822fe043769"));
            return;
        }
        
        System.out.println(SreI18n.tr("sre.auto.713147efec3b"));
        if (client.heartbeat()) {
            System.out.println(SreI18n.tr("sre.auto.fbe4471b0cf7"));
        } else {
            System.out.println(SreI18n.tr("sre.auto.6f009dd0502d"));
        }
    }
    
    /**
     * 获取服务器配置
     */
    private void handleGetConfig() {
        if (!isConnected.get()) {
            System.out.println(SreI18n.tr("sre.auto.3822fe043769"));
            return;
        }
        
        System.out.println(SreI18n.tr("sre.auto.d4fbd7a2b3fc"));
        String config = client.getConfig();
        if (config != null) {
            System.out.println(SreI18n.tr("sre.auto.532d33c924a2"));
            System.out.println(config);
        } else {
            System.out.println(SreI18n.tr("sre.auto.377a0ab9b7fd"));
        }
    }
    
    /**
     * 获取玩家列表
     */
    private void handleGetPlayers() {
        if (!isConnected.get()) {
            System.out.println(SreI18n.tr("sre.auto.3822fe043769"));
            return;
        }
        
        System.out.println(SreI18n.tr("sre.auto.b911383b3321"));
        String players = client.getPlayerList();
        if (players != null) {
            System.out.println(SreI18n.tr("sre.auto.8e1881938f0d"));
            System.out.println(players);
        } else {
            System.out.println(SreI18n.tr("sre.auto.f20f27747f0a"));
        }
    }
    
    /**
     * 获取服务器列表
     */
    private void handleGetServers() {
        if (!isConnected.get()) {
            System.out.println(SreI18n.tr("sre.auto.3822fe043769"));
            return;
        }
        
        System.out.println(SreI18n.tr("sre.auto.f9be30c4c94c"));
        String servers = client.getServerList();
        if (servers != null) {
            System.out.println(SreI18n.tr("sre.auto.a172c78a13b7"));
            System.out.println(servers);
        } else {
            System.out.println(SreI18n.tr("sre.auto.8c0070db4e0a"));
        }
    }
    
    /**
     * 获取指定玩家数据
     */
    private void handleGetPlayer(String[] parts) {
        if (!isConnected.get()) {
            System.out.println(SreI18n.tr("sre.auto.3822fe043769"));
            return;
        }
        
        if (parts.length < 2) {
            System.out.println(SreI18n.tr("sre.auto.a1a249f74f2d"));
            return;
        }
        
        String uuid = parts[1];
        System.out.println(SreI18n.tr("sre.auto.1756eaece595") + uuid);
        
        // 注意：这里需要PlayerData类的支持
        // PlayerData player = client.getPlayerData(uuid);
        // if (player != null) {
        //     System.out.println("✓ 玩家数据获取成功:");
        //     System.out.println(player.toJson());
        // } else {
        //     System.out.println("✗ 玩家数据获取失败");
        // }
        System.out.println(SreI18n.tr("sre.auto.e56ef5ae49be"));
    }
    
    /**
     * 处理配置相关命令
     */
    private void handleConfigCommands() {
        System.out.println(SreI18n.tr("sre.auto.c502e95d0c9c"));
        System.out.println(SreI18n.tr("sre.auto.aff1341055de"));
        System.out.println(SreI18n.tr("sre.auto.0bc67f31a3e0"));
        System.out.println(SreI18n.tr("sre.auto.ca968e05c459"));
        System.out.println(SreI18n.tr("sre.auto.850a8e6af7d4"));
        System.out.println(SreI18n.tr("sre.auto.12d304204691"));
        System.out.println(SreI18n.tr("sre.auto.ca5639584052"));
        
        try {
            String choice = scanner.nextLine().trim();
            
            switch (choice) {
                case "1":
                    config.displayConfig();
                    break;
                case "2":
                    editConfiguration();
                    break;
                case "3":
                    config.save();
                    System.out.println(SreI18n.tr("sre.auto.e9472910c352"));
                    break;
                case "4":
                    CYClientConfig loadedConfig = CYClientConfig.load();
                    this.config = loadedConfig;
                    // 更新客户端配置
                    this.client = new DataAccessClient(config.getHost(), config.getPort());
                    this.client.setTimeout(config.getConnectionTimeout());
                    System.out.println(SreI18n.tr("sre.auto.93bdb9d4e027"));
                    config.displayConfig();
                    break;
                case "5":
                    this.config = new CYClientConfig();
                    // 更新客户端配置
                    this.client = new DataAccessClient(config.getHost(), config.getPort());
                    this.client.setTimeout(config.getConnectionTimeout());
                    System.out.println(SreI18n.tr("sre.auto.455f2df56649"));
                    config.displayConfig();
                    break;
                default:
                    System.out.println(SreI18n.tr("sre.auto.aee6e297dca8") + choice);
            }
        } catch (Exception e) {
            System.err.println(SreI18n.tr("sre.auto.6d9fee1b124b") + e.getMessage());
        }
    }
    
    /**
     * 编辑配置
     */
    private void editConfiguration() {
        System.out.println(SreI18n.tr("sre.auto.26d19e4284f0"));
        System.out.println(SreI18n.tr("sre.auto.c1693d1d1a40"));
        config.displayConfig();
        
        try {
            System.out.print(SreI18n.tr("sre.auto.c702e9f55d28") + config.getHost() + "): ");
            String hostInput = scanner.nextLine().trim();
            if (!hostInput.isEmpty()) {
                config.setHost(hostInput);
            }
            
            System.out.print(SreI18n.tr("sre.auto.74295f079001") + config.getPort() + "): ");
            String portInput = scanner.nextLine().trim();
            if (!portInput.isEmpty()) {
                try {
                    config.setPort(Integer.parseInt(portInput));
                } catch (NumberFormatException e) {
                    System.out.println(SreI18n.tr("sre.auto.21820b17b8b0"));
                }
            }
            
            System.out.print(SreI18n.tr("sre.auto.99600c4dcd57") + config.getConnectionTimeout() + "): ");
            String timeoutInput = scanner.nextLine().trim();
            if (!timeoutInput.isEmpty()) {
                try {
                    config.setConnectionTimeout(Integer.parseInt(timeoutInput));
                } catch (NumberFormatException e) {
                    System.out.println(SreI18n.tr("sre.auto.d3d07b741c54"));
                }
            }
            
            System.out.print(SreI18n.tr("sre.auto.1c780d378ff6") + config.getMaxRetries() + "): ");
            String retriesInput = scanner.nextLine().trim();
            if (!retriesInput.isEmpty()) {
                try {
                    config.setMaxRetries(Integer.parseInt(retriesInput));
                } catch (NumberFormatException e) {
                    System.out.println(SreI18n.tr("sre.auto.eaa3f7a881c7"));
                }
            }
            
            System.out.print(SreI18n.tr("sre.auto.72ed67166f5b") + config.isAutoReconnect() + ") [true/false]: ");
            String autoReconnectInput = scanner.nextLine().trim();
            if (!autoReconnectInput.isEmpty()) {
                config.setAutoReconnect(Boolean.parseBoolean(autoReconnectInput));
            }
            
            System.out.print(SreI18n.tr("sre.auto.db6bce88fd58") + config.isDebugMode() + ") [true/false]: ");
            String debugInput = scanner.nextLine().trim();
            if (!debugInput.isEmpty()) {
                config.setDebugMode(Boolean.parseBoolean(debugInput));
            }
            
            System.out.println(SreI18n.tr("sre.auto.ff1cfcd24948"));
            config.displayConfig();
            
        } catch (Exception e) {
            System.err.println(SreI18n.tr("sre.auto.1d2209e673e0") + e.getMessage());
        }
    }
    
    /**
     * 清理资源
     */
    private void cleanup() {
        if (isConnected.get()) {
            client.disconnect();
        }
        if (scanner != null) {
            scanner.close();
        }
        System.out.println(SreI18n.tr("sre.auto.6d1b0d1c2eff"));
    }
    
    /**
     * 主方法
     */
    public static void main(String[] args) {
        System.out.println(SreI18n.tr("sre.auto.c090a8ef1dab"));
        
        // 加载配置
        CYClientConfig config = CYClientConfig.load();
        
        // 如果提供了命令行参数，覆盖配置
        if (args.length >= 2) {
            config.setHost(args[0]);
            try {
                config.setPort(Integer.parseInt(args[1]));
            } catch (NumberFormatException e) {
                System.err.println(SreI18n.tr("sre.auto.99d831d41eab") + config.getPort());
            }
            // 保存更新后的配置
            config.save();
        }
        
        ConsoleClient consoleClient = new ConsoleClient(config);
        consoleClient.start();
    }
}