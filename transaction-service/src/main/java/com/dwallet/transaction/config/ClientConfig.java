package com.dwallet.transaction.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.FormHttpMessageConverter;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.web.client.RestClient;
import java.net.http.HttpClient;
import java.time.Duration;

//gọi user-service và wallet-service bằng token của chính transaction-service (client credentials)
@Configuration
public class ClientConfig {

    private static final String REGISTRATION = "dwallet";

    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(500);

    @Bean
    public RestClient userRestClient(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
                                     @Value("${USER_SERVICE_URL}") String url) {
        return client(builder, manager, url, Duration.ofSeconds(1));
    }

    @Bean
    public RestClient walletRestClient(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
                                       @Value("${WALLET_SERVICE_URL}") String url) {
        return client(builder, manager, url, Duration.ofSeconds(2));
    }

    @Bean
    public OAuth2AuthorizedClientManager authorizedClientManager(ClientRegistrationRepository registrations,
                                                                 OAuth2AuthorizedClientService clients) {
        //lấy token cũng phải có thời gian chờ, mặc định là chờ mãi
        var tokenClient = new RestClientClientCredentialsTokenResponseClient();
        tokenClient.setRestClient(RestClient.builder()
                .requestFactory(requestFactory(Duration.ofSeconds(1)))
                .configureMessageConverters(converters -> converters
                        .addCustomConverter(new FormHttpMessageConverter())
                        .addCustomConverter(new OAuth2AccessTokenResponseHttpMessageConverter()))
                .defaultStatusHandler(new OAuth2ErrorResponseErrorHandler())
                .build());
        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registrations, clients);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder()
                .clientCredentials(grant -> grant.accessTokenResponseClient(tokenClient))
                .build());
        return manager;
    }

    private RestClient client(RestClient.Builder builder, OAuth2AuthorizedClientManager manager,
                              String url, Duration readTimeout) {
        var interceptor = new OAuth2ClientHttpRequestInterceptor(manager);
        interceptor.setClientRegistrationIdResolver(request -> REGISTRATION);
        //một token dùng chung, không phải mỗi người dùng một token
        var principal = new AnonymousAuthenticationToken(
                REGISTRATION, "transaction-service", AuthorityUtils.createAuthorityList("ROLE_SERVICE"));
        interceptor.setPrincipalResolver(request -> principal);
        return builder.clone()
                .baseUrl(url)
                .requestFactory(requestFactory(readTimeout))
                .requestInterceptor(interceptor)
                .build();
    }

    private JdkClientHttpRequestFactory requestFactory(Duration readTimeout) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .build());
        factory.setReadTimeout(readTimeout);
        return factory;
    }

}
