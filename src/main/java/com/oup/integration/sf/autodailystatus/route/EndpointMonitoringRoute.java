package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.Message;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class EndpointMonitoringRoute extends RouteBuilder {

    @Value("${email.smtp.from}")
    private String from;

    @Value("${email.smtp.to}")
    private String to;

    @Override
    public void configure() {

        from("timer://endpointMonitor?period=60000")
                .routeId("endpoint-monitor-route")

                .process(new Endpoint_Processor())

                .choice()

                .when(exchangeProperty("SEND_ALERT")
                        .isEqualTo(true))

                .process(this::prepareAlertMail)

                .toD("{{email.smtp.endpoint}}")

                .log(LoggingLevel.ERROR,
                        "High Priority Alert Mail Sent")

                .when(exchangeProperty("SEND_RECOVERY")
                        .isEqualTo(true))

                .process(this::prepareRecoveryMail)

                .toD("{{email.smtp.endpoint}}")

                .log(LoggingLevel.INFO,
                        "Recovery Mail Sent")

                .end();
    }

    private void prepareAlertMail(Exchange exchange) {

        Message in = exchange.getIn();

        String html =
                "<html>" +
                        "<body>" +
                        "<h2 style='color:red'>HIGH PRIORITY ALERT</h2>" +
                        "<p>Following endpoints are DOWN.</p>" +
                        "<table border='1'>" +
                        "<tr>" +
                        "<th>Host</th>" +
                        "<th>Port</th>" +
                        "<th>Status</th>" +
                        "<th>Error</th>" +
                        "</tr>" +
                        exchange.getProperty("ALERT_BODY")
                        +
                        "</table>" +
                        "</body>" +
                        "</html>";

        in.setBody(html);

        in.setHeader("from", from);
        in.setHeader("to", to);

        in.setHeader("subject",
                "[HIGH PRIORITY] Endpoint Connectivity Failure");

        in.setHeader("Content-Type", "text/html");

        in.setHeader("Importance", "high");
        in.setHeader("X-Priority", "1");
        in.setHeader("Priority", "urgent");
    }

    private void prepareRecoveryMail(Exchange exchange) {

        Message in = exchange.getIn();

        String html =
                "<html>" +
                        "<body>" +
                        "<h2 style='color:green'>RECOVERY ALERT</h2>" +
                        "<p>Following endpoints are UP again.</p>" +
                        "<table border='1'>" +
                        "<tr>" +
                        "<th>Host</th>" +
                        "<th>Port</th>" +
                        "<th>Status</th>" +
                        "<th>Latency</th>" +
                        "</tr>" +
                        exchange.getProperty("RECOVERY_BODY")
                        +
                        "</table>" +
                        "</body>" +
                        "</html>";

        in.setBody(html);

        in.setHeader("from", from);
        in.setHeader("to", to);

        in.setHeader("subject",
                "[RECOVERY] Endpoint Connectivity Restored");

        in.setHeader("Content-Type", "text/html");
    }
}