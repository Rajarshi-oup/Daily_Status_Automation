package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.Processor;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Base64;

public class ServiceNowIncidentProcessor implements Processor {

    public static final String PROP_SERVICENOW_RESPONSE = "SERVICENOW_RESPONSE";
    public static final String PROP_SERVICENOW_STATUS = "SERVICENOW_STATUS";

    // ✅ Credentials
    private static final String USERNAME = "integration-servicenow-alerts-user";
    private static final String PASSWORD = "vEO768Ou2o2_F2ic9eBQIxH>";

    // ✅ FIXED URL (IMPORTANT: use & not &amp;)
    private static final String API_URL =
            "https://oup.service-now.com/api/now/table/incident" +
                    "?sysparm_query=active=true^assignment_group.name=CTS_Integration_Camel^state=11" +
                    "&sysparm_fields=number,short_description,state,priority,sys_created_on,assignment_group,assigned_to" +
                    "&sysparm_limit=100";

    @Override
    public void process(Exchange exchange) throws Exception {

        StringBuilder response = new StringBuilder();

        try {
            System.out.println("Calling ServiceNow API...");
            System.out.println("URL: " + API_URL);

            URL url = new URL(API_URL);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();

            conn.setRequestMethod("GET");

            // ✅ Basic Auth
            String auth = USERNAME + ":" + PASSWORD;
            String encodedAuth = Base64.getEncoder().encodeToString(auth.getBytes());

            conn.setRequestProperty("Authorization", "Basic " + encodedAuth);
            conn.setRequestProperty("Accept", "application/json");

            int responseCode = conn.getResponseCode();
            System.out.println("ServiceNow Response Code: " + responseCode);

            if (responseCode == 200) {

                exchange.setProperty(PROP_SERVICENOW_STATUS, "SUCCESS"); // ✅ FIX

                BufferedReader reader =
                        new BufferedReader(new InputStreamReader(conn.getInputStream()));

                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();

                // ✅ Log response
                System.out.println("ServiceNow Response:");
                System.out.println(response.toString());

            } else {

                exchange.setProperty(PROP_SERVICENOW_STATUS, "FAILED"); // ✅ FIX

                System.out.println("Error calling ServiceNow API. Code: " + responseCode);
                response.append("{\"result\":[]}");
            }

        } catch (Exception e) {

            exchange.setProperty(PROP_SERVICENOW_STATUS, "FAILED"); // ✅ FIX

            System.out.println("Exception while calling ServiceNow:");
            e.printStackTrace();

            response.append("{\"result\":[]}");
        }

        // ✅ Store response in exchange
        exchange.setProperty(PROP_SERVICENOW_RESPONSE, response.toString());
    }
}

//package com.oup.integration.sf.autodailystatus.route;
//
//import com.fasterxml.jackson.databind.JsonNode;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import org.apache.camel.Exchange;
//import org.apache.camel.Processor;
//import org.springframework.stereotype.Component;
//
//import java.io.BufferedReader;
//import java.io.InputStreamReader;
//import java.net.HttpURLConnection;
//import java.net.URL;
//import java.util.Base64;
//
//@Component
//public class ServiceNowIncidentProcessor implements Processor {
//
//    public static final String PROP_INCIDENT_COUNT = "INCIDENT_COUNT";
//    public static final String PROP_SCTASK_COUNT = "SCTASK_COUNT";
//    public static final String PROP_CTASK_COUNT = "CTASK_COUNT";
//
//    public static final String PROP_INCIDENT_JSON = "INCIDENT_JSON";
//    public static final String PROP_SCTASK_JSON = "SCTASK_JSON";
//    public static final String PROP_CTASK_JSON = "CTASK_JSON";
//
//    private static final String USERNAME =
//            "integration-servicenow-alerts-user";
//
//    private static final String PASSWORD =
//            "vEO768Ou2o2_F2ic9eBQIxH>";
//
//    private final ObjectMapper mapper = new ObjectMapper();
//
//    @Override
//    public void process(Exchange exchange) throws Exception {
//
//        String incidentResponse = callServiceNow(buildIncidentUrl());
//
//        String scTaskResponse = callServiceNow(buildScTaskUrl());
//
//        String cTaskResponse = callServiceNow(buildCTaskUrl());
//
//        int incidentCount = getCount(incidentResponse);
//        int scTaskCount = getCount(scTaskResponse);
//        int cTaskCount = getCount(cTaskResponse);
//
//        exchange.setProperty(PROP_INCIDENT_COUNT, incidentCount);
//        exchange.setProperty(PROP_SCTASK_COUNT, scTaskCount);
//        exchange.setProperty(PROP_CTASK_COUNT, cTaskCount);
//
//        exchange.setProperty(PROP_INCIDENT_JSON, incidentResponse);
//        exchange.setProperty(PROP_SCTASK_JSON, scTaskResponse);
//        exchange.setProperty(PROP_CTASK_JSON, cTaskResponse);
//
//        boolean highPriority =
//                incidentCount > 0 ||
//                        scTaskCount > 0 ||
//                        cTaskCount > 0;
//
//        exchange.setProperty("SNOW_HIGH_ALERT", highPriority);
//        exchange.setProperty(
//                "SERVICENOW_STATUS",
//                highPriority ? "FAILED" : "SUCCESS");
//        System.out.println("Incident Count : " + incidentCount);
//        System.out.println("SCTASK Count   : " + scTaskCount);
//        System.out.println("CTASK Count    : " + cTaskCount);
//        System.out.println("High Alert     : " + highPriority);
//    }
//
//    private String buildIncidentUrl() {
//
//        return "https://oup.service-now.com/api/now/table/incident"
//                + "?sysparm_query=active=true"
//                + "^assignment_group.name=CTS_Integration_Camel"
//                + "^state=11"
//                + "&sysparm_fields=number,short_description,state,priority,assigned_to";
//    }
//
//    private String buildScTaskUrl() {
//
//        return "https://oup.service-now.com/api/now/table/sc_task"
//                + "?sysparm_query=active=true"
//                + "^assignment_group.name=CTS_Integration_Camel"
//                + "&sysparm_fields=number,short_description,state,priority,assigned_to";
//    }
//
//    private String buildCTaskUrl() {
//
//        return "https://oup.service-now.com/api/now/table/change_task"
//                + "?sysparm_query=active=true"
//                + "^assignment_group.name=CTS_Integration_Camel"
//                + "&sysparm_fields=number,short_description,state,priority,assigned_to";
//    }
//
//    private String callServiceNow(String apiUrl) throws Exception {
//
//        URL url = new URL(apiUrl);
//
//        HttpURLConnection conn =
//                (HttpURLConnection) url.openConnection();
//
//        conn.setRequestMethod("GET");
//
//        String auth = USERNAME + ":" + PASSWORD;
//
//        String encoded =
//                Base64.getEncoder()
//                        .encodeToString(auth.getBytes());
//
//        conn.setRequestProperty(
//                "Authorization",
//                "Basic " + encoded);
//
//        conn.setRequestProperty(
//                "Accept",
//                "application/json");
//
//        int responseCode = conn.getResponseCode();
//
//        if (responseCode != 200) {
//
//            System.out.println(
//                    "ServiceNow API Failed : "
//                            + responseCode);
//
//            return "{\"result\":[]}";
//        }
//
//        BufferedReader reader =
//                new BufferedReader(
//                        new InputStreamReader(
//                                conn.getInputStream()));
//
//        StringBuilder response =
//                new StringBuilder();
//
//        String line;
//
//        while ((line = reader.readLine()) != null) {
//            response.append(line);
//        }
//
//        reader.close();
//
//        return response.toString();
//    }
//
//    private int getCount(String json) {
//
//        try {
//
//            JsonNode root = mapper.readTree(json);
//
//            JsonNode result = root.path("result");
//
//            if (result.isArray()) {
//                return result.size();
//            }
//
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//
//        return 0;
//    }
//}