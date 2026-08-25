package com.oup.integration.sf.autodailystatus.route;

import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;

public class EmailBodyBuilderProcessor implements Processor {
	private String extractValue(String json, String key) {
	    try {
	        String search = "\"" + key + "\":\"";
	        int start = json.indexOf(search);
	        if (start == -1) return "";

	        start += search.length();
	        int end = json.indexOf("\"", start);

	        return json.substring(start, end);
	    } catch (Exception e) {
	        return "";
	    }
	}
    @Override
    public void process(Exchange exchange) {

    	String snStatus = exchange.getProperty("SERVICENOW_STATUS", String.class);
        String k8sStatus = exchange.getProperty("K8S_STATUS", String.class);
        String nrStatus = exchange.getProperty("NEWRELIC_STATUS", String.class);


        // ---- NerdGraph summary: List<Map<String,Object>> ----
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> services =
                (List<Map<String, Object>>) exchange.getProperty("NERDGRAPH_SUMMARY");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> specificServices =
                exchange.getProperty("NR_SPECIFIC_SERVICES", List.class);
        // ---- Kubernetes summary: POJO ----
        PodStatusProcessor.K8sSummary k8s =
                exchange.getProperty(
                        PodStatusProcessor.PROP_K8S_SUMMARY,
                        PodStatusProcessor.K8sSummary.class
                );
        String dataFlowStatus = "SUCCESS";

        if (specificServices != null) {
            for (Map<String, Object> row : specificServices) {

                long total = row.get("totalMessages") != null
                        ? ((Number) row.get("totalMessages")).longValue()
                        : 0;

                if (total == 0) {
                    dataFlowStatus = "FAILED";
                    break;
                }
            }
        } else {
            dataFlowStatus = "FAILED";
        }

        if (k8s == null) {
            throw new IllegalStateException(
                    "K8S_SUMMARY is missing. Ensure PodStatusProcessor runs before EmailBodyBuilderProcessor."
            );
        }

if (nrStatus == null) {
            nrStatus = (services == null || services.isEmpty()) ? "FAILED" : "SUCCESS";
        }

        if (k8sStatus == null) {
            k8sStatus = (k8s.getPodsFailed() > 0) ? "FAILED" : "SUCCESS";
        }

        // ---- Build Service rows ----
        StringBuilder serviceRows = new StringBuilder();

        if (services != null && !services.isEmpty()) {
            for (Map<String, Object> row : services) {
                serviceRows.append("<tr>")
                        .append("<td>").append(row.get("service")).append("</td>")
                        .append("<td>").append(row.get("errors")).append("</td>")
                        .append("<td>").append(row.get("totalMessages")).append("</td>")
                        .append("</tr>");
            }
        } else {
            serviceRows.append("<tr>")
                    .append("<td colspan='3'>No errors observed</td>")
                    .append("</tr>");
        }

        StringBuilder specificRows = new StringBuilder();

        if (specificServices != null && !specificServices.isEmpty()) {

            for (Map<String, Object> row : specificServices) {

                long total = row.get("totalMessages") != null
                        ? ((Number) row.get("totalMessages")).longValue()
                        : 0;

                boolean zero = total == 0;

                specificRows.append("<tr>")
                        .append("<td>").append(String.valueOf(row.get("service"))).append("</td>")
                        .append("<td style='font-weight:bold;color:")
                        .append(zero ? "#9c0006" : "#006100")
                        .append("'>")
                        .append(total)
                        .append(zero ? " ❌" : " ✅")
                        .append("</td>")
                        .append("</tr>");
            }

        } else {
            specificRows.append("<tr><td colspan='2'>No data</td></tr>");
        }

        String servicenowJson =
                exchange.getProperty(ServiceNowIncidentProcessor.PROP_SERVICENOW_RESPONSE, String.class);

        StringBuilder incidentRows = new StringBuilder();
        int count = 0;

        if (servicenowJson != null) {

            try {
                ObjectMapper mapper = new ObjectMapper();

                JsonNode root = mapper.readTree(servicenowJson);
                JsonNode resultArray = root.path("result");

                if (resultArray.isArray() && resultArray.size() > 0) {

                    for (JsonNode node : resultArray) {

                        String number = node.path("number").asText("");
                       // String state = node.path("state").asText("");
                        String priority = node.path("priority").asText("");

                        // ✅ DEBUG LOG
                        System.out.println("Parsed -> " + number + " | "  + priority);

                        incidentRows.append("<tr>")
                                .append("<td>").append(number).append("</td>")
                                .append("<td>").append(priority).append("</td>")
                                .append("</tr>");

                        count++;
                    }

                }

            } catch (Exception e) {
                incidentRows.append("<tr><td colspan='2'>Error parsing data</td></tr>");
                snStatus = "FAILED";
            }

            if (count == 0) {
                incidentRows.append("<tr><td colspan='4'>No unassigned incidents</td></tr>");
            }

        } else {
            incidentRows.append("<tr><td colspan='4'>No data available</td></tr>");
        }
		String cTaskJson =
				exchange.getProperty(
						ServiceNowCTASKsProcessor.PROP_CTASK_RESPONSE,
						String.class);
		System.out.println("CTASK JSON IN EMAIL BUILDER:");
		System.out.println(cTaskJson);
		StringBuilder cTaskRows = new StringBuilder();

		int cTaskCount = 0;

		if (cTaskJson != null) {

			try {

				ObjectMapper mapper = new ObjectMapper();

				JsonNode root = mapper.readTree(cTaskJson);

				JsonNode resultArray = root.path("result");

				if (resultArray.isArray() && resultArray.size() > 0) {

					for (JsonNode node : resultArray) {

						String number =
								node.path("number").asText("");

						String priority =
								node.path("priority").asText("");

						String shortDescription =
								node.path("short_description").asText("");

						cTaskRows.append("<tr>")
								.append("<td>").append(number).append("</td>")
								.append("<td>").append(priority).append("</td>")
								.append("<td>").append(shortDescription).append("</td>")
								.append("</tr>");

						cTaskCount++;
					}
				}

			} catch (Exception e) {

				cTaskRows.append(
						"<tr><td colspan='3'>Error parsing CTASK data</td></tr>");
			}

			if (cTaskCount == 0) {

				cTaskRows.append(
						"<tr><td colspan='3'>No Open CTASKs</td></tr>");
			}

		} else {

			cTaskRows.append(
					"<tr><td colspan='3'>No CTASK data available</td></tr>");
		}

		String cTaskStatus =
				exchange.getProperty(
						ServiceNowCTASKsProcessor.PROP_CTASK_STATUS,
						String.class);

		if (cTaskStatus == null) {
			cTaskStatus = "FAILED";
		}


        @SuppressWarnings("unchecked")
        List<PodStatusProcessor.EndpointStatus> connectivity =
                (List<PodStatusProcessor.EndpointStatus>)
                        exchange.getProperty(PodStatusProcessor.PROP_CONNECTIVITY_STATUS);
        StringBuilder connectivityRows = new StringBuilder();
        if (connectivity != null && !connectivity.isEmpty()) {
            for (PodStatusProcessor.EndpointStatus es : connectivity) {

                boolean up = "UP".equalsIgnoreCase(es.getStatus());

                connectivityRows.append("<tr>")
                    .append("<td>").append(es.getHost()).append("</td>")
                    .append("<td>").append(es.getPort()).append("</td>")
                    .append("<td style='font-weight:bold;color:")
                        .append(up ? "#006100" : "#9c0006")
                        .append("'>")
                        .append(up ? "UP ✅" : "DOWN ❌")
                        .append("</td>")
                        .append("</tr>");

            }
        } else {
            connectivityRows.append("<tr>")
                .append("<td colspan='4'>No connectivity checks configured</td>")
                .append("</tr>");
        }
        StringBuilder pendingEmailRows = new StringBuilder();
        StringBuilder credentialRows = new StringBuilder();

        credentialRows.append("<tr>")
            .append("<td>INT-49</td>")
            .append("<td>KN Warehouse</td>")
            .append("<td>par-kn-invoice-email-attachments</td>")
            .append("<td>16-Jun-25</td>")
            .append("<td>16-Jun-26</td>")
            .append("<td>")
            .append("<a href='https://login.microsoftonline.com/tenant-id/oauth2/v2.0/token' ")
            .append("style='color:#c68cff; word-break:break-all;'>")
            .append("https://login.microsoftonline.com/tenant-id/oauth2/v2.0/token")
            .append("</a>")
            .append("</td>")
            .append("</tr>");

        credentialRows.append("<tr>")
            .append("<td>INT-04, INT-72</td>")
            .append("<td>Verifone</td>")
            .append("<td>par-cc02-payment-settlement, par-cc01commedia-verifone-cardauth</td>")
            .append("<td>22-Oct-25</td>")
            .append("<td>22-Oct-26</td>")
            .append("<td>")
            .append("<a href='https://omni.verifone.cloud/v1/transaction' ")
            .append("style='color:#c68cff; word-break:break-all;'>")
            .append("https://omni.verifone.cloud/v1/transaction")
            .append("<a href='https://omni.verifone.cloud/v1/transaction/<authCode>/capture' ")
            .append("style='color:#c68cff; word-break:break-all;'>")
            .append("https://omni.verifone.cloud/v1/transaction/<authcode>/capture")
            .append("<a href='https://omni.verifone.cloud/v1/transaction/<authCode>/refund' ")
            .append("style='color:#c68cff; word-break:break-all;'>")
            .append("https://omni.verifone.cloud/v1/transaction/<authCode>/refund")
            .append("</a>")
            .append("</td>")
            .append("</tr>");
        credentialRows.append("<tr>")
        	.append("<td>NA</td>")
        	.append("<td>SSL certificate renewal for Azure API Gateway</td>")
        	.append("<td>NA</td>")
        	.append("<td>20-Nov-25</td>")
        	.append("<td>06-Dec-26</td>")
        	.append("<td>")
        	.append("Api.oup.com,api.apim.oup.com")
        	.append("</td>")
        	.append("</tr>");
        credentialRows.append("<tr>")
    		.append("<td>INT-2055</td>")
    		.append("<td>KBART1.0</td>")
    		.append("<td>kbartapisubscription</td>")
    		.append("<td>08-Jan-26</td>")
    		.append("<td>08-Jan-27</td>")
    		.append("<td>")
    		.append("<a href='https://login.microsoftonline.com/91761b62-4c45-43f5-9f0e-be8ad9b551ff/oauth2/v2.0/token' ")
    		.append("style='color:#c68cff; word-break:break-all;'>")
    		.append("https://login.microsoftonline.com/91761b62-4c45-43f5-9f0e-be8ad9b551ff/oauth2/v2.0/token")
    		.append("</a>")
    		.append("</td>")
    		.append("</tr>");
        credentialRows.append("<tr>")
    		.append("<td>INT-2044,2045</td>")
    		.append("<td>SSL certificate Expiry for Geodis API'</td>")
    		.append("<td>SAP ANZ - Falcon Integrations</td>")
    		.append("<td>25-Feb-26</td>")
    		.append("<td>25-Feb-27</td>")
    		.append("<td>")
    		.append("https4://integration.boonsoftware.com:20000")
    		.append("</td>")
    		.append("</tr>");
        credentialRows.append("<tr>")
    		.append("<td>INT-1152</td>")
    		.append("<td>Bloomberg</td>")
    		.append("<td>inter-blmbrg-xchange-rate</td>")
    		.append("<td>03-Nov-25</td>")
    		.append("<td>9-Apr-27</td>")
    		.append("<td>")
    		.append("<a href='https://api.bloomberg.com/eap/catalogs/38481/datasets/DailyFXClosingRates/snapshots/$simple%7bdate:no%E2%80%A6' ")
    		.append("style='color:#c68cff; word-break:break-all;'>")
    		.append("https://api.bloomberg.com/eap/catalogs/38481/datasets/DailyFXClosingRates/snapshots/$simple%7bdate:no%E2%80%A6")
    		.append("</a>")
    		.append("<a href='https://api.bloomberg.com/eap/catalogs/38481/datasets/DailyFXClosingRates/snapshots/$simple%7bdate:no%E2%80%A6' ")
    		.append("style='color:#c68cff; word-break:break-all;'>")
    		.append("https://api.bloomberg.com/eap/catalogs/38481/datasets/DailyFXClosingRates/snapshots/$simple%7bdate:no%E2%80%A6")
    		.append("</a>")
    		.append("</td>")
    		.append("</tr>");


        String html =
        		"<html>" +
        		"<body style='font-family:Calibri,Arial;font-size:13px;color:#000'>" +

        		"<p>Hi Team,<br/><br/>PFB Status:</p>" +

        		"<table border='1' cellpadding='6' cellspacing='0' width='100%'>" +

        		/* ✅ FIXED COLUMN WIDTHS */
        		"<colgroup>" +
        		"  <col style='width:5%'/>" +     // Sr No
        		"  <col style='width:15%'/>" +    // Task
        		"  <col style='width:10%'/>" +    // Status
        		"  <col style='width:30%'/>" +    // Comments
        		"</colgroup>" +

        		"<tr>" +
        		"  <th>Sr No</th>" +
        		"  <th>Task</th>" +
        		"  <th>Status</th>" +
        		"  <th>Comments</th>" +
        		"</tr>" +
        		"<tr>" +
        		"  <td>1</td>" +
        		"  <td>Monitor all Warehouse and Financial Services flows and connectivity of servers.</td>" +
        		"  <td style='font-weight:bold'>" + buildStatusCell("SUCCESS") + "</td>"+
        		"  <td>" +
        		"    Everything is working fine.<br/><br/>" +

        		"    <b>Endpoint Connectivity Status</b><br/>" +
        		"    <table border='1' cellpadding='4' cellspacing='0' width='100%' style='margin-top:6px'>" +
        		"      <colgroup>" +
        		"        <col style='width:45%'/>" +
        		"        <col style='width:15%'/>" +
        		"        <col style='width:20%'/>" +
        		"      </colgroup>" +
        		"      <tr style='background:#f2f2f2;font-weight:bold'>" +
        		"        <th>Endpoint</th>" +
        		"        <th>Port</th>" +
        		"        <th>Status</th>" +
        		"      </tr>" +
        		         connectivityRows.toString() +
        		"    </table>" +
        		"  </td>" +
        		"</tr>" +
        		"<tr>" +
        		"  <td>2</td>" +
        		"  <td>Check New Relic dashboard for integration services and verify if any failures are observed.</td>" +
        		"  <td style= font-weight:bold'>" + buildStatusCell(nrStatus)+ "</td>" +
        		"  <td>" +
        		"    <b>Service Stats (Last 6 Hours)</b><br/>" +
        		"    <table border='1' cellpadding='4' cellspacing='0' width='100%' style='margin-top:6px'>" +
        		"      <colgroup>" +
        		"        <col style='width:50%'/>" +
        		"        <col style='width:25%'/>" +
        		"        <col style='width:25%'/>" +
        		"      </colgroup>" +
        		"      <tr>" +
        		"        <th>Service</th>" +
        		"        <th>Errors</th>" +
        		"        <th>Total Messages</th>" +
        		"      </tr>" +
        		 serviceRows.toString() +
        		"</table>" +

//"<br/><b>Specific Service Monitoring (Last 6 Hours)</b><br/>" +
//"<table border='1' cellpadding='4' cellspacing='0' width='100%' style='margin-top:6px'>" +
//"<tr><th>Service</th><th>Total Messages</th></tr>" +
//specificRows.toString() +
//"</table>"+
        		"  </td>" +
        		"</tr>" +

        		"<tr>" +
        		"  <td>3</td>" +
        		"  <td>Kubernetes Health</td>" +
        		"  <td style= font-weight:bold'>" + buildStatusCell(k8sStatus) + "</td>" +
        		"  <td>" +
        		"    <b>Pods</b><br/>" +
        		"    Running: " + k8s.getPodsRunning() + ", " +
        		"    Pending: " + k8s.getPodsPending() + ", " +
        		"    Succeeded: " + k8s.getPodsSucceeded() + ", " +
        		"    Failed: " + k8s.getPodsFailed() + ", " +
        		"    Unknown: " + k8s.getPodsUnknown() + "<br/><br/>" +

        		"    <b>Deployments</b><br/>" +
        		"    Running: " + k8s.getDepRunning() + ", " +
        		"    Pending: " + k8s.getDepPending() + ", " +
        		"    Unknown: " + k8s.getDepUnknown() +
        		"  </td>" +
        		"</tr>" +
        		"<tr>" +
        		"  <td>5</td>" +
        		"  <td>Check Data Flow for Past 24 Hours for financial and warehouse services</td>" +
        		"  <td style= font-weight:bold'>" + buildStatusCell(nrStatus)+ "</td>" +
        		"  <td>" +
        		"    <b>Specific Service Data Flow (Last 24 Hours)</b><br/>" +

        		"    <table border='1' cellpadding='4' cellspacing='0' width='100%' style='margin-top:6px'>" +
        		"      <tr>" +
        		"        <th>Service</th>" +
        		"        <th>Total Messages</th>" +
        		"      </tr>" +
        		        specificRows.toString() +
        		"    </table>" +

        		"  </td>" +
        		"</tr>"+
						"<tr>" +
						"  <td>5</td>" +
						"  <td>Open Change Tasks (CTASK)</td>" +
						"  <td style='font-weight:bold'>" + buildStatusCell(cTaskStatus) + "</td>" +
						"  <td>" +
						"    <b>Open CTASKs</b><br/>" +
						"    <table border='1' cellpadding='4' cellspacing='0' width='100%' style='margin-top:6px'>" +
						"      <tr>" +
						"        <th>CTASK Number</th>" +
						"        <th>Priority</th>" +
						"        <th>Description</th>" +
						"      </tr>" +
						cTaskRows.toString() +
						"    </table>" +
						"  </td>" +
						"</tr>"+

"<tr>" +
"  <td>4</td>" +
"  <td>ServiceNow Unassigned Incidents</td>" +
"  <td style='font-weight:bold'>" + buildStatusCell(snStatus)+ "</td>" +
"  <td>" +
"    <b>Unassigned Incidents</b><br/>" +
"    <table border='1' cellpadding='4' cellspacing='0' width='100%' style='margin-top:6px'>" +
"      <tr>" +
"        <th>Incident Number</th>" +
"        <th>Priority</th>" +
"      </tr>" +
         incidentRows.toString() +
"    </table>" +
"  </td>" +
"</tr>"+
        		"</table>" +
//
        "<br/><br/>" +

        "<table border='1' cellpadding='6' cellspacing='0' width='100%' style='table-layout:fixed'>" +
        "<colgroup>" +
        "<col style='width:8%'>" +
        "<col style='width:12%'>" +
        "<col style='width:18%'>" +
        "<col style='width:12%'>" +
        "<col style='width:12%'>" +
        "<col style='width:38%'>" +
        "</colgroup>" +

        "<tr style='background:#4f5b00;color:#ffffff;font-weight:bold'>" +
        "<th>#Integration</th>" +
        "<th>App Code / Name</th>" +
        "<th>Camel Service Name</th>" +
        "<th>Credential Last Updated</th>" +
        "<th>Valid Till</th>" +
        "<th>Endpoint</th>" +
        "</tr>" +

        credentialRows +

        "</table>" +

        "<br/>Regards,<br/><b>Integration Camel Support Team</b>" +
        "</body></html>";


        exchange.getIn().setBody(html);
        exchange.getIn().setHeader("Content-Type", "text/html");
    }
private String buildStatusCell(String status) {
        if ("SUCCESS".equalsIgnoreCase(status)) {
            return "<span style='color:green;font-weight:bold'>Completed</span>";
        } else {
            return "<span style='color:red;font-weight:bold'>Incomplete<br/>" +
                   "<span style='font-weight:normal'>Needs manual check</span></span>";
        }}}