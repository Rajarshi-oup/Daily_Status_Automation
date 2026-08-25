package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.stereotype.Component;
@Component
public class NerdGraphRoute extends RouteBuilder {

    @Override
    public void configure() {

        onException(Exception.class)
            .process(e -> {
                Exception ex = e.getProperty(Exchange.EXCEPTION_CAUGHT, Exception.class);
                System.out.println("❌ Exception in NerdGraph route:");
                if (ex != null) {
                    ex.printStackTrace(System.out);
                } else {
                    System.out.println("null");
                }
            })
            .handled(true);

        from("direct://NEW_RELIC_ERROR")
            .process(e -> System.out.println("✅ Route triggered. Calling NerdGraph..."))
            .process(new NerdGraphProcessor());
    }
}
