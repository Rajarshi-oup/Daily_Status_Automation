package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.LoggingLevel;
import org.apache.camel.builder.RouteBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class FetchOauthTokenRoute extends RouteBuilder {

  private final Logger logger = LoggerFactory.getLogger(getClass().getSimpleName());

  @Override
  public void configure() throws Exception {

    from("direct:fetchOAuthToken").routeId(this.getClass().getSimpleName())
      .log(LoggingLevel.INFO, logger, "OauthAccessToken generated started")
      .setHeader(Exchange.HTTP_METHOD, constant("POST"))
      .setHeader(Exchange.CONTENT_TYPE, constant("application/x-www-form-urlencoded"))
      .setBody(simple("{{azure.oauthTokenRestEndpoint.requestBody}}"))
      .toD("{{azure.oauthTokenRestEndpoint.url}}")
      .setHeader("accessToken", jsonpath("$.access_token"))
      .log(LoggingLevel.INFO, logger, "OauthAccessToken generated successfully")
    .end();
  }
}