package com.oup.integration.sf.autodailystatus.route;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class Endpoint_Check implements Processor {

    private static final Logger log = LoggerFactory.getLogger(Endpoint_Check.class);

    /** Exchange property keys */
    public static final String PROP_K8S_SUMMARY = "K8S_SUMMARY";
    public static final String PROP_K8S_NAMESPACES_USED = "K8S_NAMESPACES_USED";
    public static final String PROP_K8S_TOTAL_PODS = "K8S_TOTAL_PODS";
    public static final String PROP_K8S_TOTAL_DEPLOYMENTS = "K8S_TOTAL_DEPLOYMENTS";
    public static final String PROP_CONNECTIVITY_STATUS = "CONNECTIVITY_STATUS";

    // -------------------------------------------------------------------------
    // DTOs
    // -------------------------------------------------------------------------

    public static class K8sSummary {
        private int totalPods;
        private int podsRunning;
        private int podsPending;
        private int podsSucceeded;
        private int podsFailed;
        private int podsUnknown;

        private int totalDeployments;
        private int depRunning;
        private int depPending;
        private int depUnknown;

        public int getTotalPods() { return totalPods; }
        public void setTotalPods(int totalPods) { this.totalPods = totalPods; }

        public int getPodsRunning() { return podsRunning; }
        public void setPodsRunning(int podsRunning) { this.podsRunning = podsRunning; }

        public int getPodsPending() { return podsPending; }
        public void setPodsPending(int podsPending) { this.podsPending = podsPending; }

        public int getPodsSucceeded() { return podsSucceeded; }
        public void setPodsSucceeded(int podsSucceeded) { this.podsSucceeded = podsSucceeded; }

        public int getPodsFailed() { return podsFailed; }
        public void setPodsFailed(int podsFailed) { this.podsFailed = podsFailed; }

        public int getPodsUnknown() { return podsUnknown; }
        public void setPodsUnknown(int podsUnknown) { this.podsUnknown = podsUnknown; }

        public int getTotalDeployments() { return totalDeployments; }
        public void setTotalDeployments(int totalDeployments) { this.totalDeployments = totalDeployments; }

        public int getDepRunning() { return depRunning; }
        public void setDepRunning(int depRunning) { this.depRunning = depRunning; }

        public int getDepPending() { return depPending; }
        public void setDepPending(int depPending) { this.depPending = depPending; }

        public int getDepUnknown() { return depUnknown; }
        public void setDepUnknown(int depUnknown) { this.depUnknown = depUnknown; }
    }

    public static class EndpointStatus {
        private String host;
        private int port;
        private String status;
        private long latencyMs;
        private String error;

        public EndpointStatus(String host, int port, String status, long latencyMs, String error) {
            this.host = host;
            this.port = port;
            this.status = status;
            this.latencyMs = latencyMs;
            this.error = error;
        }

        public String getHost() { return host; }
        public int getPort() { return port; }
        public String getStatus() { return status; }
        public long getLatencyMs() { return latencyMs; }
        public String getError() { return error; }
    }

    // -------------------------------------------------------------------------
    // Processor
    // -------------------------------------------------------------------------

    @Override
    public void process(Exchange exchange) throws Exception {

        String api = exchange.getContext().resolvePropertyPlaceholders("{{k8s.api}}").trim();
        String namespacesRaw = exchange.getContext().resolvePropertyPlaceholders("{{k8s.namespaces}}").trim();

        if (!api.startsWith("http")) {
            api = "https://" + api;
        }

        String bearer = exchange.getIn().getHeader("Authorization", String.class);
        if (bearer == null || bearer.isBlank()) {
            bearer = "Bearer " +
                exchange.getContext().resolvePropertyPlaceholders("{{k8s.token}}");
        }

        HttpClient client = createTrustAllHttpClient();
        ObjectMapper mapper = new ObjectMapper();

        List<String> namespaces = resolveNamespaces(client, mapper, bearer, api, namespacesRaw);
        exchange.setProperty(PROP_K8S_NAMESPACES_USED, namespaces);

        Map<String, Integer> podPhase = new LinkedHashMap<>();
        podPhase.put("Running", 0);
        podPhase.put("Pending", 0);
        podPhase.put("Succeeded", 0);
        podPhase.put("Failed", 0);
        podPhase.put("Unknown", 0);

        int totalPods = 0;
        int totalDeployments = 0;
        int depRunning = 0;
        int depPending = 0;
        int depUnknown = 0;

        for (String ns : namespaces) {

            JsonNode podsRoot = getJson(client, mapper, bearer,
                    api + "/api/v1/namespaces/" + ns + "/pods");

            for (JsonNode pod : podsRoot.path("items")) {
                totalPods++;

                String phase = pod.path("status").path("phase").asText("Unknown");

                boolean waiting = false;
                for (JsonNode cs : pod.path("status").path("containerStatuses")) {
                    if (cs.has("state") && cs.path("state").has("waiting")) {
                        waiting = true;
                        break;
                    }
                }
                if (waiting) phase = "Pending";

                podPhase.put(phase, podPhase.getOrDefault(phase, 0) + 1);
            }

            JsonNode depRoot = getJson(client, mapper, bearer,
                    api + "/apis/apps/v1/namespaces/" + ns + "/deployments");

            for (JsonNode dep : depRoot.path("items")) {
                totalDeployments++;

                int replicas = dep.path("status").path("replicas").asInt(0);
                int available = dep.path("status").path("availableReplicas").asInt(0);

                if (replicas > 0 && available > 0) depRunning++;
                else if (replicas > 0) depPending++;
                else depUnknown++;
            }
        }

        // ---------------- Connectivity Check ----------------
        List<EndpointStatus> connectivity = new ArrayList<>();
        connectivity.add(tcpProbe("ftptest.ingramcontent.com", 22, 5000));
        connectivity.add(tcpProbe("HKHKOAPP11.hk.oup.com", 3300, 15000));
        exchange.setProperty(PROP_CONNECTIVITY_STATUS, connectivity);

        // ---------------- Logging ----------------
        log.info("========== Kubernetes Summary ==========");
        log.info("Namespaces: {}", namespaces);
        log.info("Pods ({}): {}", totalPods, podPhase);
        log.info("Deployments ({}): Running={}, Pending={}, Unknown={}",
                totalDeployments, depRunning, depPending, depUnknown);

        log.info("---------- Connectivity Checks ----------");
        for (EndpointStatus es : connectivity) {
            if ("UP".equals(es.getStatus())) {
                log.info("{}:{} => UP ({} ms)", es.getHost(), es.getPort(), es.getLatencyMs());
            } else {
                log.warn("{}:{} => DOWN ({} ms) [{}]",
                        es.getHost(), es.getPort(), es.getLatencyMs(), es.getError());
            }
        }
        log.info("========================================");

        K8sSummary summary = new K8sSummary();
        summary.setTotalPods(totalPods);
        summary.setPodsRunning(podPhase.get("Running"));
        summary.setPodsPending(podPhase.get("Pending"));
        summary.setPodsSucceeded(podPhase.get("Succeeded"));
        summary.setPodsFailed(podPhase.get("Failed"));
        summary.setPodsUnknown(podPhase.get("Unknown"));

        summary.setTotalDeployments(totalDeployments);
        summary.setDepRunning(depRunning);
        summary.setDepPending(depPending);
        summary.setDepUnknown(depUnknown);

        exchange.setProperty(PROP_K8S_SUMMARY, summary);
        exchange.setProperty(PROP_K8S_TOTAL_PODS, totalPods);
        exchange.setProperty(PROP_K8S_TOTAL_DEPLOYMENTS, totalDeployments);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private EndpointStatus tcpProbe(String host, int port, int timeoutMs) {
        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            long latency = (System.nanoTime() - start) / 1_000_000;
            return new EndpointStatus(host, port, "UP", latency, null);
        } catch (Exception e) {
            long latency = (System.nanoTime() - start) / 1_000_000;
            return new EndpointStatus(host, port, "DOWN", latency, e.getMessage());
        }
    }

    private HttpClient createTrustAllHttpClient() throws Exception {
        TrustManager[] trustAll = new TrustManager[]{
            new X509TrustManager() {
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                public void checkClientTrusted(X509Certificate[] c, String a) {}
                public void checkServerTrusted(X509Certificate[] c, String a) {}
            }
        };
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, trustAll, new SecureRandom());

        return HttpClient.newBuilder()
                .sslContext(ctx)
                .connectTimeout(Duration.ofSeconds(30))
                .build();
    }

    private JsonNode getJson(HttpClient client, ObjectMapper mapper,
                             String bearer, String url) throws Exception {

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", bearer)
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> resp =
                client.send(req, HttpResponse.BodyHandlers.ofString());

        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new RuntimeException("HTTP " + resp.statusCode() + " calling " + url);
        }
        return mapper.readTree(resp.body());
    }

    private List<String> resolveNamespaces(HttpClient client,
                                          ObjectMapper mapper,
                                          String bearer,
                                          String api,
                                          String namespacesRaw) throws Exception {

        if (!"ALL".equalsIgnoreCase(namespacesRaw)) {
            List<String> list = new ArrayList<>();
            for (String n : namespacesRaw.split(",")) {
                if (!n.trim().isEmpty()) list.add(n.trim());
            }
            return list;
        }

        JsonNode root = getJson(client, mapper, bearer, api + "/api/v1/namespaces");
        List<String> all = new ArrayList<>();
        for (JsonNode item : root.path("items")) {
            all.add(item.path("metadata").path("name").asText());
        }
        return all;
    }
}
