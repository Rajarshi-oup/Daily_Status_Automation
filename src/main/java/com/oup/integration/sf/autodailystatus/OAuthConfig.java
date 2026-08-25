package com.oup.integration.sf.autodailystatus;

import org.apache.camel.CamelContext;
import org.apache.camel.component.mail.microsoft.authenticator.MicrosoftExchangeOnlineOAuth2MailAuthenticator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OAuthConfig {

    private final CamelContext camelContext;

    public OAuthConfig(CamelContext camelContext) {
        this.camelContext = camelContext;
    }

    @Bean("auth")
    public MicrosoftExchangeOnlineOAuth2MailAuthenticator exchangeAuthenticator() throws Exception {

        // ✅ Resolve Azure Key Vault values AFTER Camel is initialized
        String tenantId = camelContext.resolvePropertyPlaceholders(
                "{{email.smtp.tenant-id}}");

        String clientId = camelContext.resolvePropertyPlaceholders(
                "{{email.smtp.client-id}}");

        String clientSecret = camelContext.resolvePropertyPlaceholders(
                "{{email.smtp.client-secret}}");

        String user = camelContext.resolvePropertyPlaceholders(
                "{{email.smtp.username}}");

        return new MicrosoftExchangeOnlineOAuth2MailAuthenticator(
                tenantId,
                clientId,
                clientSecret,
                user
        );
    }
}