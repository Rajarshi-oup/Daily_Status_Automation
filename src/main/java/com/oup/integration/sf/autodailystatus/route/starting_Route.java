package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class starting_Route extends RouteBuilder {


  private final Logger logger = LoggerFactory.getLogger(getClass().getSimpleName());

  @Override
  public void configure() {

    onException(Exception.class)
      .handled(true)
      .log(LoggingLevel.ERROR, logger, "Campaign Leads Data to the topic due to Exception\n${exception.message}\n${exception.stacktrace}")
    .end();

    from("file:C:\\Users\\2438797\\eclipse-workspace\\OUP_Services\\Auto_Daily_status_email\\src\\main\\resources\\input?noop=true")
    .toD("direct://sendEmailNotification")
    .end();
  }
}