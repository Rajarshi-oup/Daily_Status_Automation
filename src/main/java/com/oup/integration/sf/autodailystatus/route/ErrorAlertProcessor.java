//package com.oup.integration.sf.autodailystatus.route;
//
//import org.apache.camel.Exchange;
//import org.apache.camel.Processor;
//import org.springframework.stereotype.Component;
//
//import java.util.*;
//import java.util.concurrent.ConcurrentHashMap;
//
//@Component
//public class ErrorAlertProcessor implements Processor {
//
//	private static final int ERROR_THRESHOLD = 50;
//
//	private static final Map<String, Long> PREVIOUS_ERRORS =
//			new ConcurrentHashMap<>();
//
//	@Override
//	public void process(Exchange exchange) throws Exception {
//
//		List<Map<String, Object>> summary =
//				exchange.getProperty(
//						NerdGraphProcessor_1hr.PROP_NERDGRAPH_SUMMARY,
//						List.class);
//
//		boolean sendMail = false;
//
//		StringBuilder htmlRows = new StringBuilder();
//
//		if (summary != null) {
//
//			for (Map<String, Object> row : summary) {
//
//				String service =
//						String.valueOf(row.get("service"));
//
//				long currentErrors =
//						((Number) row.get("errors")).longValue();
//
//				long previousErrors =
//						PREVIOUS_ERRORS.getOrDefault(service, currentErrors);
//
//				long increase =
//						currentErrors - previousErrors;
//
//				if (increase >= ERROR_THRESHOLD) {
//
//					sendMail = true;
//
//					htmlRows.append("<tr>")
//							.append("<td>").append(service).append("</td>")
//							.append("<td>").append(previousErrors).append("</td>")
//							.append("<td>").append(currentErrors).append("</td>")
//							.append("<td>").append(increase).append("</td>")
//							.append("</tr>");
//				}
//
//				PREVIOUS_ERRORS.put(service, currentErrors);
//			}
//		}
//
//		exchange.setProperty("ERROR_ALERT", sendMail);
//		exchange.setProperty("ERROR_ALERT_ROWS", htmlRows.toString());
//	}
//}
package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ErrorAlertProcessor implements Processor {

	private static final Logger log =
			LoggerFactory.getLogger(ErrorAlertProcessor.class);

	private static final int ERROR_THRESHOLD = 50;

	@Override
	public void process(Exchange exchange) throws Exception {

		boolean sendMail = false;

		StringBuilder htmlRows = new StringBuilder();

		List<Map<String, Object>> summary =
				exchange.getProperty(
						NerdGraphProcessor_1hr.PROP_NERDGRAPH_SUMMARY,
						List.class);

		if (summary == null || summary.isEmpty()) {

			log.info("No services returned from NerdGraph");

			exchange.setProperty("ERROR_ALERT", false);
			exchange.setProperty("ERROR_ALERT_ROWS", "");

			return;
		}

		for (Map<String, Object> row : summary) {

			String service =
					String.valueOf(row.get("service"));

			long errors =
					((Number) row.get("errors")).longValue();

			long totalMessages =
					row.get("totalMessages") == null
							? 0
							: ((Number) row.get("totalMessages")).longValue();

			log.info(
					"Service={}, Errors={}, TotalMessages={}",
					service,
					errors,
					totalMessages);

			if (errors > ERROR_THRESHOLD) {

				sendMail = true;

				htmlRows.append("<tr>")
						.append("<td>").append(service).append("</td>")
						.append("<td>").append(errors).append("</td>")
						.append("<td>").append(totalMessages).append("</td>")
						.append("</tr>");

				log.warn(
						"Service {} crossed threshold. Errors={}",
						service,
						errors);
			}
		}

		exchange.setProperty("ERROR_ALERT", sendMail);
		exchange.setProperty("ERROR_ALERT_ROWS", htmlRows.toString());

		log.info("ERROR_ALERT={}", sendMail);
	}
}