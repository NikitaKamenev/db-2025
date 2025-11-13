package ru.kamenev.db.cluster;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.File;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "app.cluster.role", havingValue = "master")
public class ReplicaLauncher {
    private static final Logger LOG = LoggerFactory.getLogger(ReplicaLauncher.class);
    
    private final ClusterConfig config;
    private final List<Process> replicaProcesses = new ArrayList<>();

    public ReplicaLauncher(ClusterConfig config) {
        this.config = config;
    }
    
    private String getMasterUrl() {
        String masterUrl = config.getMasterUrl();
        if (masterUrl == null || masterUrl.isEmpty()) {
            return "http://localhost:8080";
        }
        return masterUrl;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void launchReplicas() {
        int shards = config.getShards();
        int replicasPerShard = config.getReplicasPerShard();
        int totalReplicas = shards * replicasPerShard;
        
        if (totalReplicas == 0) {
            LOG.info("No replicas to launch (shards={}, replicasPerShard={})", shards, replicasPerShard);
            return;
        }
        
        LOG.info("Launching {} replica instances ({} shards × {} replicas per shard)", 
            totalReplicas, shards, replicasPerShard);
        
        String jarPath = findJarPath();
        if (jarPath == null) {
            LOG.error("Cannot find application jar file. Replicas will not be launched automatically.");
            LOG.error("Please start replicas manually using: java -jar <jar-path> --spring.profiles.active=replica<N>");
            return;
        }
        
        for (int i = 1; i <= totalReplicas; i++) {
            launchReplica(jarPath, i);
        }

        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdownReplicas));
    }
    
    private void launchReplica(String jarPath, int replicaNumber) {
        try {
            int port = 8080 + replicaNumber;
            String nodeId = "replica" + replicaNumber;
            String profile = "replica";
            
            List<String> command = new ArrayList<>();
            command.add("java");
            command.add("-jar");
            command.add(jarPath);
            command.add("--spring.profiles.active=" + profile);
            command.add("--server.port=" + port);
            command.add("--app.cluster.nodeId=" + nodeId);
            command.add("--app.db.rootDir=./dbs-" + nodeId);
            command.add("--app.audit.file=logs/audit-" + nodeId + ".log");

            java.util.Map<String, String> env = new java.util.HashMap<>(System.getenv());
            env.put("REPLICA_NODE_ID", nodeId);
            env.put("REPLICA_PORT", String.valueOf(port));
            env.put("MASTER_URL", getMasterUrl());

            File logsDir = new File("logs");
            if (!logsDir.exists()) {
                logsDir.mkdirs();
            }
            
            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.environment().putAll(env);
            processBuilder.redirectOutput(ProcessBuilder.Redirect.appendTo(
                new File("logs/replica" + replicaNumber + ".log")));
            processBuilder.redirectError(ProcessBuilder.Redirect.appendTo(
                new File("logs/replica" + replicaNumber + "-error.log")));
            
            Process process = processBuilder.start();
            replicaProcesses.add(process);

            Thread.sleep(1000);
            
            if (process.isAlive()) {
                LOG.info("Launched replica{} on port {} (PID: {})", replicaNumber, port, process.pid());
            } else {
                LOG.warn("Replica{} process exited immediately with code {}", replicaNumber, process.exitValue());
            }
        } catch (Exception e) {
            LOG.error("Failed to launch replica{}: {}", replicaNumber, e.getMessage(), e);
        }
    }
    
    private String findJarPath() {
        String[] possiblePaths = {
            "target/db-1.0.0-SNAPSHOT.jar",
            "../target/db-1.0.0-SNAPSHOT.jar",
            "./db-1.0.0-SNAPSHOT.jar",
            System.getProperty("user.dir") + "/target/db-1.0.0-SNAPSHOT.jar"
        };
        
        for (String path : possiblePaths) {
            File file = new File(path);
            if (file.exists() && file.isFile()) {
                LOG.debug("Found jar file at: {}", file.getAbsolutePath());
                return file.getAbsolutePath();
            }
        }

        try {
            java.net.URL codeSourceUrl = ru.kamenev.db.Application.class.getProtectionDomain()
                .getCodeSource().getLocation();
            String codeSource = codeSourceUrl.getPath();

            if (codeSource.startsWith("file:")) {
                codeSource = codeSource.substring(5);
            }
            codeSource = URLDecoder.decode(codeSource, StandardCharsets.UTF_8);
            
            if (codeSource.endsWith(".jar")) {
                File jarFile = new File(codeSource);
                if (jarFile.exists()) {
                    LOG.debug("Found jar file via classpath: {}", jarFile.getAbsolutePath());
                    return jarFile.getAbsolutePath();
                }
            }
        } catch (Exception e) {
            LOG.debug("Could not determine jar path from classpath: {}", e.getMessage());
        }
        
        return null;
    }
    
    private void shutdownReplicas() {
        LOG.info("Shutting down {} replica processes...", replicaProcesses.size());
        for (Process process : replicaProcesses) {
            if (process.isAlive()) {
                try {
                    process.destroy();
                    boolean terminated = process.waitFor(5, TimeUnit.SECONDS);
                    if (!terminated) {
                        LOG.warn("Replica process did not terminate gracefully, forcing shutdown");
                        process.destroyForcibly();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    process.destroyForcibly();
                }
            }
        }
        replicaProcesses.clear();
    }
}

