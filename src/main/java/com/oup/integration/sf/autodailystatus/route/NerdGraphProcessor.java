//package com.oup.integration.sf.autodailystatus.route;
//
//import com.fasterxml.jackson.databind.JsonNode;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import com.fasterxml.jackson.databind.node.ObjectNode;
//import org.apache.camel.Exchange;
//import org.apache.camel.Processor;
//import org.springframework.stereotype.Component;
//
//import javax.net.ssl.SSLContext;
//import javax.net.ssl.SSLParameters;
//import javax.net.ssl.TrustManager;
//import javax.net.ssl.X509TrustManager;
//import java.net.InetSocketAddress;
//import java.net.ProxySelector;
//import java.net.URI;
//import java.net.http.HttpClient;
//import java.net.http.HttpRequest;
//import java.net.http.HttpResponse;
//import java.security.SecureRandom;
//import java.security.cert.X509Certificate;
//import java.time.Duration;
//import java.util.ArrayList;
//import java.util.List;
//import java.util.HashMap;
//import java.util.Map;
//
//@Component
//public class NerdGraphProcessor implements Processor {
//
//    // Keys used in Exchange properties
//    public static final String PROP_NERDGRAPH_SUMMARY = "NERDGRAPH_SUMMARY";
//    public static final String PROP_NERDGRAPH_RESULTS_JSON = "NERDGRAPH_RESULTS_JSON";
//    public static final String PROP_SPECIFIC_SERVICES = "NR_SPECIFIC_SERVICES";
//
//    private final ObjectMapper mapper = new ObjectMapper();
//
//    /** Simple DTO for downstream email builder */
//    public static class ServiceStats {
//        private String serviceName;
//        private long errors;
//        private long totalMessages;
//        private Double lastReceived; // keep as Double because sometimes it comes as scientific notation
//
//        public ServiceStats(String serviceName, long errors, long totalMessages, Double lastReceived) {
//            this.serviceName = serviceName;
//            this.errors = errors;
//            this.totalMessages = totalMessages;
//            this.lastReceived = lastReceived;
//        }
//
//        public String getServiceName() { return serviceName; }
//        public long getErrors() { return errors; }
//        public long getTotalMessages() { return totalMessages; }
//        public Double getLastReceived() { return lastReceived; }
//    }
//
//    @Override
//    public void process(Exchange exchange) throws Exception {
//
//        // ---- Read properties ----
//        String endpoint  = exchange.getContext().resolvePropertyPlaceholders("{{nr.endpoint}}").trim();
//        String apiKey    = exchange.getContext().resolvePropertyPlaceholders("{{nr.apiKey}}").trim();
//        String accountId = exchange.getContext().resolvePropertyPlaceholders("{{nr.accountId}}").trim();
//        String nrql      = exchange.getContext().resolvePropertyPlaceholders("{{nr.nrql}}");
//        String nrqlSpecific = exchange.getContext().resolvePropertyPlaceholders("{{nr.nrql.specific}}");
//
//        String proxyHost = exchange.getContext().resolvePropertyPlaceholders("{{proxy.host}}").trim();
//        String proxyPort = exchange.getContext().resolvePropertyPlaceholders("{{proxy.port}}").trim();
//        String trustAll  = exchange.getContext().resolvePropertyPlaceholders("{{nr.ssl.trustAll}}").trim();
//
//        if (endpoint.isEmpty() || apiKey.isEmpty() || accountId.isEmpty()) {
//            System.out.println("❌ Missing config. Please set nr.endpoint, nr.apiKey, nr.accountId in application.properties");
//            exchange.setProperty(PROP_NERDGRAPH_SUMMARY, new ArrayList<ServiceStats>());
//            return;
//        }
//
//        // sanitize NRQL to avoid hidden newlines
//        nrql = (nrql == null ? "" : nrql).trim().replace("\r", " ").replace("\n", " ");
//
//        System.out.println("✅ Route triggered. Calling NerdGraph...");
//        System.out.println("DEBUG NRQL = [" + nrql + "]");
//
//        // ---- Build HTTP client ----
//        HttpClient client = buildHttpClient(proxyHost, proxyPort, "true".equalsIgnoreCase(trustAll));
//
//        // ---- Build GraphQL ----
//        String gql =
//            "{ actor { account(id: " + accountId +
//            ") { nrql(query: \"" + escapeForGraphQLString(nrql) +
//            "\") { results } } } }";
//
//        System.out.println("DEBUG GraphQL = " + gql);
//
//        // ---- Prepare JSON payload ----
//        ObjectNode payload = mapper.createObjectNode();
//        payload.put("query", gql);
//
//        // ---- HTTP request ----
//        HttpRequest req = HttpRequest.newBuilder()
//            .uri(URI.create(endpoint))
//            .timeout(Duration.ofSeconds(60))
//            .header("Content-Type", "application/json")
//            .header("API-Key", apiKey)
//            .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
//            .build();
//
//        // ---- Execute ----
//        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
//
//        System.out.println("✅ NerdGraph HTTP Status: " + resp.statusCode());
//
//        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
//            System.out.println("Response body:\n" + resp.body());
//            exchange.setProperty(PROP_NERDGRAPH_SUMMARY, new ArrayList<ServiceStats>());
//            return;
//        }
//
//        JsonNode root = mapper.readTree(resp.body());
//
//        // ---- GraphQL errors ----
//        if (root.has("errors")) {
//            System.out.println("❌ NerdGraph returned errors:");
//            System.out.println(root.get("errors").toPrettyString());
//            exchange.setProperty(PROP_NERDGRAPH_SUMMARY, new ArrayList<ServiceStats>());
//            return;
//        }
//        JsonNode results = root.path("data")
//                .path("actor")
//                .path("account")
//                .path("nrql")
//                .path("results");
//
//        System.out.println("\n===== Services with Errors (Summary) =====");
//
//        boolean foundError = false;
//        List<Map<String, Object>> summary = new ArrayList<>();
//
//        if (results.isArray()) {
//            for (JsonNode r : results) {
//
//                long errors = r.has("ERRORS") ? r.get("ERRORS").asLong() : 0;
//
//                if (errors > 0) {
//                    foundError = true;
//
//                    String serviceName =
//                            r.has("appName") ? r.get("appName").asText()
//                                    : r.has("facet") ? r.get("facet").asText()
//                                    : "UNKNOWN";
//
//                    long totalMessages =
//                            r.has("Total Messages") ? r.get("Total Messages").asLong() : 0;
//
//                    Double lastReceived =
//                            r.has("Last Received") ? r.get("Last Received").asDouble() : null;
//
//                    // print logs (same as before)
//                    System.out.println("Service: " + serviceName +
//                            ", Errors: " + errors +
//                            ", Total Messages: " + totalMessages);
//
//                    // store as Map (email builder-friendly)
//                    Map<String, Object> row = new HashMap<>();
//                    row.put("service", serviceName);
//                    row.put("errors", errors);
//                    row.put("totalMessages", totalMessages);
//                    row.put("lastReceived", lastReceived);
//                    summary.add(row);
//                }
//            }
//        }
//
//        if (!foundError) {
//            System.out.println("No services with errors in the selected time window.");
//        }
//
//        System.out.println("=========================================");
//
//        // ✅ store for EmailBodyBuilderProcessor
//        exchange.setProperty("NERDGRAPH_SUMMARY", summary);}
//
//    /** Escape text that will be embedded inside GraphQL string literal. */
//    private static String escapeForGraphQLString(String s) {
//        if (s == null) return "";
//        return s.replace("\\", "\\\\").replace("\"", "\\\"");
//    }
//
//    /** Build HttpClient with optional proxy and optional trustAll SSL. Never returns null. */
//    private static HttpClient buildHttpClient(String proxyHost, String proxyPort, boolean trustAll) {
//        try {
//            HttpClient.Builder b = HttpClient.newBuilder()
//                .connectTimeout(Duration.ofSeconds(30));
//
//            if (proxyHost != null && !proxyHost.isBlank()
//                && proxyPort != null && !proxyPort.isBlank()) {
//
//                int port = Integer.parseInt(proxyPort.trim());
//                b.proxy(ProxySelector.of(new InetSocketAddress(proxyHost.trim(), port)));
//            }
//
//            if (trustAll) {
//                TrustManager[] trustManagers = new TrustManager[]{
//                    new X509TrustManager() {
//                        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
//                        public void checkClientTrusted(X509Certificate[] certs, String authType) {}
//                        public void checkServerTrusted(X509Certificate[] certs, String authType) {}
//                    }
//                };
//
//                SSLContext sc = SSLContext.getInstance("TLS");
//                sc.init(null, trustManagers, new SecureRandom());
//                b.sslContext(sc);
//
//                SSLParameters sslParams = new SSLParameters();
//                sslParams.setEndpointIdentificationAlgorithm(null);
//                b.sslParameters(sslParams);
//            }
//
//            return b.build();
//        } catch (Exception e) {
//            throw new RuntimeException("Failed to create HttpClient (check proxy.host/proxy.port and SSL settings)", e);
//        }
//    }
//}

package com.oup.integration.sf.autodailystatus.route;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.springframework.stereotype.Component;

import javax.net.ssl.*;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.*;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.*;

@Component
public class NerdGraphProcessor implements Processor {

    public static final String PROP_NERDGRAPH_SUMMARY = "NERDGRAPH_SUMMARY";
    public static final String PROP_ZERO_MSG_SERVICES = "NR_ZERO_MSG_SERVICES";
    public static final String PROP_SPECIFIC_SERVICES = "NR_SPECIFIC_SERVICES";

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public void process(Exchange exchange) throws Exception {

        // ✅ Read configs
        String endpoint  = exchange.getContext().resolvePropertyPlaceholders("{{nr.endpoint}}").trim();
        String apiKey    = exchange.getContext().resolvePropertyPlaceholders("{{nr.apiKey}}").trim();
        String accountId = exchange.getContext().resolvePropertyPlaceholders("{{nr.accountId}}").trim();
        String nrql      = exchange.getContext().resolvePropertyPlaceholders("{{nr.nrql}}");
        String nrqlSpecific = exchange.getContext().resolvePropertyPlaceholders("{{nr.specific}}");

        String proxyHost = exchange.getContext().resolvePropertyPlaceholders("{{proxy.host}}").trim();
        String proxyPort = exchange.getContext().resolvePropertyPlaceholders("{{proxy.port}}").trim();
        String trustAll  = exchange.getContext().resolvePropertyPlaceholders("{{nr.ssl.trustAll}}").trim();

        // ✅ Validate
        if (endpoint.isEmpty() || apiKey.isEmpty() || accountId.isEmpty()) {
            System.out.println("❌ Missing config");
            exchange.setProperty(PROP_NERDGRAPH_SUMMARY, new ArrayList<>());
            return;
        }

        nrql = sanitize(nrql);
        nrqlSpecific = sanitize(nrqlSpecific);

        HttpClient client = buildHttpClient(proxyHost, proxyPort, "true".equalsIgnoreCase(trustAll));

        // ✅ MAIN QUERY
        JsonNode results = executeNRQL(client, endpoint, apiKey, accountId, nrql);

        List<Map<String, Object>> summary = new ArrayList<>();
        List<String> zeroMsgServices = new ArrayList<>();

        if (results != null && results.isArray()) {

            for (JsonNode r : results) {

                String serviceName =
                        r.has("appName") ? r.get("appName").asText()
                                : r.has("facet") ? r.get("facet").asText()
                                : "UNKNOWN";

                long errors = r.has("ERRORS") ? r.get("ERRORS").asLong() : 0;
                long totalMessages = r.has("Total Messages") ? r.get("Total Messages").asLong() : 0;

                // ✅ Error services
                if (errors > 0) {
                    Map<String, Object> row = new HashMap<>();
                    row.put("service", serviceName);
                    row.put("errors", errors);
                    row.put("totalMessages", totalMessages);
                    summary.add(row);
                }

                // ✅ Zero message services
                if (totalMessages == 0) {
                    zeroMsgServices.add(serviceName);
                }
            }
        }

        // ✅ SECOND QUERY (specific services)
        JsonNode specificResults = null;

        if (nrqlSpecific != null && !nrqlSpecific.trim().isEmpty()) {

            System.out.println("Running Specific NRQL...");
            System.out.println("Query = " + nrqlSpecific);

            specificResults = executeNRQL(client, endpoint, apiKey, accountId, nrqlSpecific);
        }

        List<Map<String, Object>> specificServices = new ArrayList<>();

        if (specificResults != null && specificResults.isArray()) {

            for (JsonNode r : specificResults) {

                String serviceName =
                        r.has("appName") ? r.get("appName").asText()
                                : r.has("facet") ? r.get("facet").asText()
                                : "UNKNOWN";

                long totalMessages =
                        r.has("Total Messages") ? r.get("Total Messages").asLong() : 0;

                Map<String, Object> row = new HashMap<>();
                row.put("service", serviceName);
                row.put("totalMessages", totalMessages);
                if (totalMessages == 0) {
                specificServices.add(row);
                }
                System.out.println("✅ Specific -> " + serviceName +
                        " | Messages: " + totalMessages);
            }

        } else {
            System.out.println("⚠️ No data from specific NRQL");
        }
        // ✅ Store everything
        exchange.setProperty(PROP_NERDGRAPH_SUMMARY, summary);
        exchange.setProperty(PROP_ZERO_MSG_SERVICES, zeroMsgServices);
        exchange.setProperty(PROP_SPECIFIC_SERVICES, specificServices);

        System.out.println("✅ NerdGraph processing complete");
    }

    // ✅ Reusable NRQL executor (clean design)
    private JsonNode executeNRQL(HttpClient client, String endpoint,
                                 String apiKey, String accountId, String nrql) {
        try {

            String gql =
                "{ actor { account(id: " + accountId +
                ") { nrql(query: \"" + escape(nrql) +
                "\") { results } } } }";

            ObjectNode payload = mapper.createObjectNode();
            payload.put("query", gql);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("API-Key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                    .build();

            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                System.out.println("❌ NRQL failed: " + response.statusCode());
                return null;
            }

            JsonNode root = mapper.readTree(response.body());

            if (root.has("errors")) {
                System.out.println("❌ GraphQL errors: " + root.get("errors"));
                return null;
            }

            return root.path("data")
                    .path("actor")
                    .path("account")
                    .path("nrql")
                    .path("results");

        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    // ✅ Utils

    private static String sanitize(String s) {
        return (s == null ? "" : s.trim().replace("\r", " ").replace("\n", " "));
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static HttpClient buildHttpClient(String proxyHost, String proxyPort, boolean trustAll) {
        try {
            HttpClient.Builder builder = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(30));

            if (!proxyHost.isBlank() && !proxyPort.isBlank()) {
                builder.proxy(ProxySelector.of(
                        new InetSocketAddress(proxyHost, Integer.parseInt(proxyPort))));
            }

            if (trustAll) {
                TrustManager[] trustManagers = new TrustManager[]{
                        new X509TrustManager() {
                            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                            public void checkClientTrusted(X509Certificate[] xcs, String s) {}
                            public void checkServerTrusted(X509Certificate[] xcs, String s) {}
                        }
                };

                SSLContext sc = SSLContext.getInstance("TLS");
                sc.init(null, trustManagers, new SecureRandom());

                builder.sslContext(sc);
            }

            return builder.build();

        } catch (Exception e) {
            throw new RuntimeException("HTTP client creation failed", e);
        }
    }
}