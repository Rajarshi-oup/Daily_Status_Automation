package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class Endpoint_Processor implements Processor {

    private static final Map<String,String> PREVIOUS_STATE =
            new ConcurrentHashMap<>();
    private static final Map<String, Integer> FAILURE_COUNT =
            new ConcurrentHashMap<>();
    private static final Map<String, Boolean> ALERT_SENT =
            new ConcurrentHashMap<>();
    @Override
    public void process(Exchange exchange) throws Exception {

        List<EndpointStatus> endpoints = new ArrayList<>();

        endpoints.add(
                tcpProbe("ftptest.ingramcontent.com",22,5000));

        endpoints.add(
                tcpProbe("HKHKOAPP11.hk.oup.com",3300,10000));

        StringBuilder alertBody = new StringBuilder();
        StringBuilder recoveryBody = new StringBuilder();

        boolean sendAlert = false;
        boolean sendRecovery = false;

//        for (EndpointStatus endpoint : endpoints) {
//
//            String endpointKey =
//                    endpoint.getHost() + ":" + endpoint.getPort();
//
//            String currentStatus = endpoint.getStatus();
//
//            String previousStatus =
//                    PREVIOUS_STATE.getOrDefault(endpointKey, "UP");
//
//            if ("DOWN".equals(currentStatus)
//                    && "UP".equals(previousStatus)) {
//
//                sendAlert = true;
//
//                alertBody.append("<tr>")
//                        .append("<td>").append(endpoint.getHost()).append("</td>")
//                        .append("<td>").append(endpoint.getPort()).append("</td>")
//                        .append("<td style='color:red'>DOWN</td>")
//                        .append("<td>")
//                        .append(endpoint.getError())
//                        .append("</td>")
//                        .append("</tr>");
//            }
//
//            if ("UP".equals(currentStatus)
//                    && "DOWN".equals(previousStatus)) {
//
//                sendRecovery = true;
//
//                recoveryBody.append("<tr>")
//                        .append("<td>").append(endpoint.getHost()).append("</td>")
//                        .append("<td>").append(endpoint.getPort()).append("</td>")
//                        .append("<td style='color:green'>UP</td>")
//                        .append("<td>")
//                        .append(endpoint.getLatencyMs())
//                        .append(" ms")
//                        .append("</td>")
//                        .append("</tr>");
//            }
//
//            PREVIOUS_STATE.put(endpointKey, currentStatus);
//        }
        for (EndpointStatus endpoint : endpoints) {

            String endpointKey =
                    endpoint.getHost() + ":" + endpoint.getPort();

            String currentStatus =
                    endpoint.getStatus();

            int failures =
                    FAILURE_COUNT.getOrDefault(endpointKey, 0);

            if ("DOWN".equals(currentStatus)) {

                failures++;

                FAILURE_COUNT.put(endpointKey, failures);

                System.out.println(
                        endpointKey
                                + " failure count = "
                                + failures);

                if (failures >= 15 &&
                        !ALERT_SENT.getOrDefault(endpointKey, false)) {

                    sendAlert = true;

                    alertBody.append("<tr>")
                            .append("<td>").append(endpoint.getHost()).append("</td>")
                            .append("<td>").append(endpoint.getPort()).append("</td>")
                            .append("<td style='color:red'>DOWN</td>")
                            .append("<td>")
                            .append("Endpoint unreachable for ")
                            .append(failures)
                            .append(" consecutive minutes")
                            .append("</td>")
                            .append("</tr>");

                    ALERT_SENT.put(endpointKey, true);
                }

            } else {

                /*
                 * Endpoint recovered
                 */

                if (ALERT_SENT.getOrDefault(endpointKey, false)) {

                    sendRecovery = true;

                    recoveryBody.append("<tr>")
                            .append("<td>").append(endpoint.getHost()).append("</td>")
                            .append("<td>").append(endpoint.getPort()).append("</td>")
                            .append("<td style='color:green'>UP</td>")
                            .append("<td>")
                            .append(endpoint.getLatencyMs())
                            .append(" ms")
                            .append("</td>")
                            .append("</tr>");
                }

                FAILURE_COUNT.put(endpointKey, 0);

                ALERT_SENT.put(endpointKey, false);
            }

            PREVIOUS_STATE.put(endpointKey, currentStatus);
        }
        exchange.setProperty("SEND_ALERT", sendAlert);
        exchange.setProperty("SEND_RECOVERY", sendRecovery);
        exchange.setProperty("ALERT_BODY", alertBody.toString());
        exchange.setProperty("RECOVERY_BODY", recoveryBody.toString());
    }

    private EndpointStatus tcpProbe(
            String host,
            int port,
            int timeoutMs) {

        long start = System.nanoTime();

        try (Socket socket = new Socket()) {

            socket.connect(
                    new InetSocketAddress(host, port),
                    timeoutMs);

            long latency =
                    (System.nanoTime() - start) / 1_000_000;

            return new EndpointStatus(
                    host,
                    port,
                    "UP",
                    latency,
                    null);

        } catch (Exception e) {

            long latency =
                    (System.nanoTime() - start) / 1_000_000;

            return new EndpointStatus(
                    host,
                    port,
                    "DOWN",
                    latency,
                    e.getMessage());
        }
    }
}