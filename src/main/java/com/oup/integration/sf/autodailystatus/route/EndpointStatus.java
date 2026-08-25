package com.oup.integration.sf.autodailystatus.route;

public class EndpointStatus {

    private String host;
    private int port;
    private String status;
    private long latencyMs;
    private String error;

    public EndpointStatus(String host,
                          int port,
                          String status,
                          long latencyMs,
                          String error) {
        this.host = host;
        this.port = port;
        this.status = status;
        this.latencyMs = latencyMs;
        this.error = error;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getStatus() {
        return status;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public String getError() {
        return error;
    }
}
