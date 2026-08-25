package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Base64;

public class ServiceNowCTASKsProcessor implements Processor {

    public static final String PROP_CTASK_RESPONSE = "CTASK_RESPONSE";
    public static final String PROP_CTASK_STATUS = "CTASK_STATUS";

    private static final String USERNAME =
            "integration-servicenow-alerts-user";

    private static final String PASSWORD =
            "vEO768Ou2o2_F2ic9eBQIxH>";

    private static final String API_URL =
            "https://oup.service-now.com/api/now/table/change_task" +
                    "?sysparm_query=active=true^assignment_group.name=CTS_Integration_Camel" +
                    "&sysparm_fields=number,short_description,state,priority,sys_created_on,assignment_group,assigned_to" +
                    "&sysparm_limit=100";

    @Override
    public void process(Exchange exchange) throws Exception {

        StringBuilder response = new StringBuilder();

        try {

            System.out.println("Calling ServiceNow CTASK API...");
            System.out.println("URL: " + API_URL);

            URL url = new URL(API_URL);

            HttpURLConnection conn =
                    (HttpURLConnection) url.openConnection();

            conn.setRequestMethod("GET");

            String auth = USERNAME + ":" + PASSWORD;

            String encodedAuth =
                    Base64.getEncoder()
                            .encodeToString(auth.getBytes());

            conn.setRequestProperty(
                    "Authorization",
                    "Basic " + encodedAuth);

            conn.setRequestProperty(
                    "Accept",
                    "application/json");

            int responseCode = conn.getResponseCode();

            System.out.println(
                    "CTASK Response Code: " + responseCode);

            if (responseCode == 200) {

                exchange.setProperty(
                        PROP_CTASK_STATUS,
                        "SUCCESS");

                BufferedReader reader =
                        new BufferedReader(
                                new InputStreamReader(
                                        conn.getInputStream()));

                String line;

                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }

                reader.close();

                System.out.println("CTASK Response:");
                System.out.println(response);

            } else {

                exchange.setProperty(
                        PROP_CTASK_STATUS,
                        "FAILED");

                response.append("{\"result\":[]}");
            }

        } catch (Exception e) {

            exchange.setProperty(
                    PROP_CTASK_STATUS,
                    "FAILED");

            e.printStackTrace();

            response.append("{\"result\":[]}");
        }

        exchange.setProperty(
                PROP_CTASK_RESPONSE,
                response.toString());
    }
}