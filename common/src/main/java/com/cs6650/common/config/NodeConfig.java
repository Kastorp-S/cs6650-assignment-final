package com.cs6650.common.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Configuration for a single KV database node, populated from environment variables.
 *
 * Environment variables consumed:
 *   MODE              — "leader-follower" or "leaderless"
 *   ROLE              — "leader", "follower", or "leaderless"
 *   NODE_ID           — unique identifier for this node
 *   WRITE_QUORUM_SIZE — W value for quorum writes
 *   READ_QUORUM_SIZE  — R value for quorum reads
 *   FOLLOWER_URLS     — comma-separated follower base URLs (leader-follower mode)
 *   PEER_URLS         — comma-separated peer base URLs (leaderless mode)
 */
public class NodeConfig {

    private String mode;
    private String role;
    private String nodeId;
    private List<String> followerUrls = new ArrayList<>();
    private List<String> peerUrls = new ArrayList<>();
    private int writeQuorumSize;
    private int readQuorumSize;

    public static NodeConfig fromEnv() {
        NodeConfig config = new NodeConfig();
        config.mode = System.getenv().getOrDefault("MODE", "leader-follower");
        config.role = System.getenv().getOrDefault("ROLE", "follower");
        config.nodeId = System.getenv().getOrDefault("NODE_ID", "node-1");
        config.writeQuorumSize = Integer.parseInt(
                System.getenv().getOrDefault("WRITE_QUORUM_SIZE", "5"));
        config.readQuorumSize = Integer.parseInt(
                System.getenv().getOrDefault("READ_QUORUM_SIZE", "1"));

        String followerEnv = System.getenv().getOrDefault("FOLLOWER_URLS", "");
        if (!followerEnv.isBlank()) {
            config.followerUrls = Arrays.stream(followerEnv.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .toList();
        }

        String peerEnv = System.getenv().getOrDefault("PEER_URLS", "");
        if (!peerEnv.isBlank()) {
            config.peerUrls = Arrays.stream(peerEnv.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .toList();
        }
        return config;
    }

    public String getMode()           { return mode; }
    public String getRole()           { return role; }
    public String getNodeId()         { return nodeId; }
    public List<String> getFollowerUrls() { return followerUrls; }
    public List<String> getPeerUrls()     { return peerUrls; }
    public int getWriteQuorumSize()   { return writeQuorumSize; }
    public int getReadQuorumSize()    { return readQuorumSize; }
}
