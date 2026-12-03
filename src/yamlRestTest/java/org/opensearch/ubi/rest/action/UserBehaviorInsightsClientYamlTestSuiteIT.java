/*
 * Copyright OpenSearch Contributors
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.ubi.rest.action;

import static org.opensearch.client.RestClientBuilder.DEFAULT_MAX_CONN_PER_ROUTE;
import static org.opensearch.client.RestClientBuilder.DEFAULT_MAX_CONN_TOTAL;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.apache.hc.client5.http.auth.AuthScope;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManager;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.ClientTlsStrategyBuilder;
import org.apache.hc.client5.http.ssl.NoopHostnameVerifier;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.message.BasicHeader;
import org.apache.hc.core5.http.nio.ssl.TlsStrategy;
import org.apache.hc.core5.ssl.SSLContextBuilder;
import org.apache.hc.core5.util.Timeout;
import org.junit.After;
import org.opensearch.client.Request;
import org.opensearch.client.RestClient;
import org.opensearch.client.RestClientBuilder;
import org.opensearch.common.Booleans;
import org.opensearch.common.settings.Settings;
import org.opensearch.common.unit.TimeValue;
import org.opensearch.common.util.concurrent.ThreadContext;
import org.opensearch.test.rest.yaml.ClientYamlTestCandidate;
import org.opensearch.test.rest.yaml.OpenSearchClientYamlSuiteTestCase;

import com.carrotsearch.randomizedtesting.annotations.Name;
import com.carrotsearch.randomizedtesting.annotations.ParametersFactory;

@SuppressWarnings("unchecked")
public class UserBehaviorInsightsClientYamlTestSuiteIT extends OpenSearchClientYamlSuiteTestCase {

    public UserBehaviorInsightsClientYamlTestSuiteIT(@Name("yaml") ClientYamlTestCandidate testCandidate) {
        super(testCandidate);
    }

    @ParametersFactory
    public static Iterable<Object[]> parameters() throws Exception {
        return OpenSearchClientYamlSuiteTestCase.createParameters();
    }

    /**
     * True when the test cluster runs the Security plugin, i.e. {@code -Dsecurity.enabled=true}.
     */
    protected static boolean isHttps() {
        return Booleans.parseBoolean(System.getProperty("https"), false);
    }

    @Override
    protected String getProtocol() {
        return isHttps() ? "https" : "http";
    }

    @Override
    protected Settings restAdminSettings() {
        // The admin client is only used for cleanup; do not fail on deprecation warnings.
        return Settings.builder().put("strictDeprecationMode", false).build();
    }

    @Override
    protected RestClient buildClient(Settings settings, HttpHost[] hosts) throws IOException {
        RestClientBuilder builder = RestClient.builder(hosts);
        if (isHttps()) {
            configureHttpsClient(builder, settings);
        } else {
            configureClient(builder, settings);
        }
        builder.setStrictDeprecationMode(settings.getAsBoolean("strictDeprecationMode", true));
        return builder.build();
    }

    /**
     * With Security installed, the default {@code wipeAllIndices} deletes {@code *}, which the plugin
     * rejects for its own index. Keep the indices and remove the ones the suites create instead.
     */
    @Override
    protected boolean preserveIndicesUponCompletion() {
        return isHttps();
    }

    @After
    public void wipeUbiTestIndices() throws Exception {
        if (!isHttps()) {
            return;
        }
        // UbiActionFilter indexes the captured query after the search response has been sent, without
        // waiting for the write. Let that write finish so the delete below removes the index instead of
        // racing it; otherwise ubi_queries can reappear in the next test and break its "does not exist" check.
        assertBusy(() -> {
            Request tasks = new Request("GET", "/_tasks");
            tasks.addParameter("actions", "indices:data/write/*");
            Map<String, Object> nodes = (Map<String, Object>) entityAsMap(adminClient().performRequest(tasks)).get("nodes");
            for (Object node : nodes.values()) {
                Map<String, Object> pending = (Map<String, Object>) ((Map<String, Object>) node).get("tasks");
                assertTrue("pending write tasks: " + pending, pending == null || pending.isEmpty());
            }
        }, 10, TimeUnit.SECONDS);
        Request delete = new Request("DELETE", "/ubi_queries,ubi_events,ecommerce*");
        delete.addParameter("ignore_unavailable", "true");
        delete.addParameter("allow_no_indices", "true");
        delete.addParameter("expand_wildcards", "all");
        adminClient().performRequest(delete);
    }

    /**
     * Builds an HTTPS client that authenticates with the {@code user}/{@code password} system properties
     * and trusts the demo certificates of the Security test cluster.
     */
    protected static void configureHttpsClient(RestClientBuilder builder, Settings settings) {
        Map<String, String> headers = ThreadContext.buildDefaultHeaders(settings);
        Header[] defaultHeaders = new Header[headers.size()];
        int i = 0;
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            defaultHeaders[i++] = new BasicHeader(entry.getKey(), entry.getValue());
        }
        builder.setDefaultHeaders(defaultHeaders);
        builder.setHttpClientConfigCallback(httpClientBuilder -> {
            String userName = Optional.ofNullable(System.getProperty("user"))
                .orElseThrow(() -> new RuntimeException("user name is missing"));
            String password = Optional.ofNullable(System.getProperty("password"))
                .orElseThrow(() -> new RuntimeException("password is missing"));
            BasicCredentialsProvider credentialsProvider = new BasicCredentialsProvider();
            credentialsProvider.setCredentials(new AuthScope(null, -1), new UsernamePasswordCredentials(userName, password.toCharArray()));
            try {
                // The test cluster uses self-signed demo certificates, so trust them and skip hostname checks.
                final TlsStrategy tlsStrategy = ClientTlsStrategyBuilder.create()
                    .setHostnameVerifier(NoopHostnameVerifier.INSTANCE)
                    .setSslContext(SSLContextBuilder.create().loadTrustMaterial(null, (chains, authType) -> true).build())
                    .build();
                final PoolingAsyncClientConnectionManager connectionManager = PoolingAsyncClientConnectionManagerBuilder.create()
                    .setMaxConnPerRoute(DEFAULT_MAX_CONN_PER_ROUTE)
                    .setMaxConnTotal(DEFAULT_MAX_CONN_TOTAL)
                    .setTlsStrategy(tlsStrategy)
                    .build();
                return httpClientBuilder.setDefaultCredentialsProvider(credentialsProvider).setConnectionManager(connectionManager);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        final String socketTimeoutString = settings.get(CLIENT_SOCKET_TIMEOUT);
        final TimeValue socketTimeout = TimeValue.parseTimeValue(
            socketTimeoutString == null ? "60s" : socketTimeoutString,
            CLIENT_SOCKET_TIMEOUT
        );
        builder.setRequestConfigCallback(
            conf -> conf.setResponseTimeout(Timeout.ofMilliseconds(Math.toIntExact(socketTimeout.getMillis())))
        );
        if (settings.hasValue(CLIENT_PATH_PREFIX)) {
            builder.setPathPrefix(settings.get(CLIENT_PATH_PREFIX));
        }
    }

}
