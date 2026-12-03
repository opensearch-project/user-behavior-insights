/*
 * Copyright OpenSearch Contributors
 * SPDX-License-Identifier: Apache-2.0
 *
 * The OpenSearch Contributors require contributions made to
 * this file be licensed under the Apache-2.0 license or a
 * compatible open source license.
 */
package org.opensearch.ubi.rest.action;

import java.io.IOException;

import org.apache.hc.core5.http.HttpHost;
import org.junit.BeforeClass;
import org.opensearch.client.Request;
import org.opensearch.client.ResponseException;
import org.opensearch.client.RestClient;
import org.opensearch.client.RestClientBuilder;
import org.opensearch.common.Booleans;
import org.opensearch.common.settings.Settings;
import org.opensearch.test.rest.OpenSearchRestTestCase;

/**
 * Verifies that the security-enabled run really talks to a cluster that enforces authentication,
 * so the YAML suites cannot pass against an unsecured cluster by mistake.
 */
public class SecurityEnabledIT extends OpenSearchRestTestCase {

    @BeforeClass
    public static void requireSecurity() {
        assumeTrue(
            "Security-enabled test cluster required",
            Booleans.parseBoolean(System.getProperty("security.enabled"), false)
        );
    }

    @Override
    protected String getProtocol() {
        return "https";
    }

    @Override
    protected boolean preserveIndicesUponCompletion() {
        // wipeAllIndices deletes "*", which the Security plugin rejects for its own index.
        return true;
    }

    @Override
    protected RestClient buildClient(Settings settings, HttpHost[] hosts) throws IOException {
        RestClientBuilder builder = RestClient.builder(hosts);
        UserBehaviorInsightsClientYamlTestSuiteIT.configureHttpsClient(builder, settings);
        return builder.build();
    }

    public void testSecurityIsEnabled() throws IOException {
        var response = client().performRequest(new Request("GET", "/_plugins/_security/authinfo"));
        assertEquals("admin", entityAsMap(response).get("user_name"));

        // An explicit invalid Authorization header overrides the client's default credentials.
        Request rejected = new Request("POST", "/_plugins/ubi/initialize");
        rejected.setOptions(rejected.getOptions().toBuilder().addHeader("Authorization", "Basic aW52YWxpZDppbnZhbGlk"));
        ResponseException failure = expectThrows(ResponseException.class, () -> client().performRequest(rejected));
        assertEquals(401, failure.getResponse().getStatusLine().getStatusCode());
    }

}
