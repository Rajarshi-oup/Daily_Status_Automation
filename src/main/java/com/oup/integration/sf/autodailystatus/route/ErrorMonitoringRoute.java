package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.Message;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ErrorMonitoringRoute extends RouteBuilder {

	@Value("${email.smtp.from}")
	private String from;

	@Value("${email.smtp.to}")
	private String to;

	@Override
	public void configure() {

		onException(Exception.class)
				.handled(true)
				.log("Error Monitoring Failed : ${exception.message}");

		from("timer://errorMonitor?fixedRate=true&period=60000&delay=0")
				.routeId("newrelic-error-monitor")
				.log("Started error monitor")

				.process(new NerdGraphProcessor_1hr())

				.process(new ErrorAlertProcessor())

				.choice()

				.when(exchangeProperty("ERROR_ALERT")
						.isEqualTo(true))

				.process(this::prepareAlertEmail)

				.toD("{{email.smtp.endpoint}}")

				.log("High Priority Error Alert Sent")

				.end();
	}

	private void prepareAlertEmail(Exchange exchange) {

		Message in = exchange.getIn();

		String html =
				"<html><body>"
						+ "<h2 style='color:red'>HIGH PRIORITY ALERT</h2>"
						+ "<p>The following services have error counts greater than 50.</p>"

						+ "<table border='1' cellpadding='5'>"
						+ "<tr>"
						+ "<th>Service</th>"
						+ "<th>Error Count</th>"
						+ "<th>Total Messages</th>"
						+ "</tr>"

						+ exchange.getProperty("ERROR_ALERT_ROWS")

						+ "</table>"
						+ "</body></html>";

		in.setBody(html);

		in.setHeader("from", from);
		in.setHeader("to", to);

		in.setHeader(
				"subject",
				"[HIGH PRIORITY] Error Count Spike Detected");

		in.setHeader("Content-Type", "text/html");
		in.setHeader("Importance", "high");
		in.setHeader("Priority", "urgent");
		in.setHeader("X-Priority", "1");
	}
}