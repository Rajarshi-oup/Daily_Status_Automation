package com.oup.integration.sf.autodailystatus.route;

import java.nio.charset.StandardCharsets;
import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.Message;
import org.apache.camel.builder.RouteBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
@Component
public class SendReportViaEmailRoute extends RouteBuilder {

  @Value("${email.smtp.from}")
  private String from;

  @Value("${email.smtp.to}")
  private String to;

  @Value("${email.smtp.sub}")
  private String sub;

  private final Logger logger = LoggerFactory.getLogger(getClass().getSimpleName());

  @Override
  public void configure() throws Exception {

    onException(Exception.class).handled(true)
        .log(LoggingLevel.ERROR, logger,"Unable to Send the Report via Email\n${exception.message}\n${exception.stacktrace}")
    .end();
    from("direct://sendEmailNotification")
    .routeId(this.getClass().getSimpleName())

    .process(new PodStatusProcessor())
    .process(new NerdGraphProcessor())
    .process(new ServiceNowIncidentProcessor())
            .process(new ServiceNowCTASKsProcessor())
    .process(new EmailBodyBuilderProcessor())
    .process(this::prepareEmail)

    .log(LoggingLevel.INFO, logger, "Trying to Send Email Notification")
    .toD("{{email.smtp.endpoint}}")
    .log(LoggingLevel.INFO, logger, "Sent the Email Notification Successfully");
  }
  private void prepareEmail(Exchange exchange) {
	    Message in = exchange.getIn();

	    // Format: 26 April 2026
	    String today =
	            LocalDate.now()
	            .format(DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH));

	    String subjectWithDate = "Daily Status " + today;

	    in.setHeader("from", from);
	    in.setHeader("to", to);
	    in.setHeader("subject", subjectWithDate);
	    in.setHeader("Content-Type", "text/html");
	}}